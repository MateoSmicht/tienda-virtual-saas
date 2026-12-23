package lumato.desarrolo.tiendavirtual.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import lumato.desarrolo.tiendavirtual.dto.PickingDTO;
import lumato.desarrolo.tiendavirtual.dto.PickingDTO.*;
import lumato.desarrolo.tiendavirtual.model.*;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.MetodoPago;
import lumato.desarrolo.tiendavirtual.model.enums.TipoMovimientoStock;
import lumato.desarrolo.tiendavirtual.repository.ItemCompraMayoristaRepository;
import lumato.desarrolo.tiendavirtual.repository.MovimientoStockRepository;
import lumato.desarrolo.tiendavirtual.repository.PedidoRepository;
import lumato.desarrolo.tiendavirtual.repository.ProductoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Preparación de los pedidos online. Lo que está en el local se junta por pedido; lo que no, se compra en
 * el mayorista con una lista que suma varios pedidos y, al terminar, se reparte entre ellos.
 *
 * El stock de la venta lo descuenta el cambio de estado del pedido, como siempre. Lo que se compra en el
 * mayorista entra al stock como cualquier compra: así las dos cosas se compensan.
 */
@Service
@Transactional
public class PickingService {

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private ItemCompraMayoristaRepository compraRepository;

    @Autowired
    private MovimientoStockRepository movimientoStockRepository;

    @Autowired
    private AuthService authService;

    @Transactional(readOnly = true)
    public PickingDTO ver() {
        Long negocioId = negocio().getId();
        return new PickingDTO(
                pedidoRepository.buscarParaPreparar(negocioId).stream().map(PickingService::convertir).toList(),
                compraRepository.buscarCompra(negocioId).stream()
                        .map(i -> new Comprado(convertir(i.getProducto()), i.getCantidad(), i.getCosto())).toList());
    }

    // ---------- En el local ----------

    /** Manda cantidades finales y no "sumar uno": si se repite por mala conexión, el resultado es el mismo. */
    public void cambiarItem(Long pedidoId, Long itemId, CambioItem cambio) {
        Pedido pedido = pedidoEnPreparacion(pedidoId);
        DetallePedido item = buscarItem(pedido, itemId);

        if (cambio.preparada() != null) {
            if (cambio.preparada() < 0 || cambio.preparada() > item.getCantidad()) {
                throw new IllegalStateException("El pedido lleva " + item.getCantidad() + " de " + item.getProducto().getNombre() + ".");
            }
            item.setCantidadPreparada(cambio.preparada());
        }
        if (cambio.enMayorista() != null) item.setEnMayorista(cambio.enMayorista());
    }

    public void llevarAlMayorista(List<Long> pedidoIds) {
        if (pedidoIds == null || pedidoIds.isEmpty()) throw new IllegalStateException("Elegí al menos un pedido.");
        pedidoIds.stream().distinct().sorted().map(this::pedidoEnPreparacion)
                .flatMap(p -> p.getDetalles().stream())
                .filter(d -> d.unidadesQueFaltan() > 0)
                .forEach(d -> d.setEnMayorista(true));
    }

    /**
     * Deja el pedido listo. Lo que no se juntó queda anotado como faltante. Si el pedido todavía no está pago,
     * los faltantes se sacan y baja el total; si ya está pago, se informa cuánto hay que devolver.
     */
    public void cerrar(Long pedidoId) {
        Pedido pedido = pedidoEnPreparacion(pedidoId);
        List<DetallePedido> faltan = pedido.getDetalles().stream().filter(d -> d.unidadesQueFaltan() > 0).toList();

        if (!faltan.isEmpty()) {
            if (pedido.getDetalles().stream().allMatch(d -> d.unidadesPreparadas() == 0)) {
                throw new IllegalStateException("Todavía no juntaste ningún producto. Si no lo vas a entregar, cancelalo desde Pedidos.");
            }
            pedido.setFaltantes(faltan.stream()
                    .map(d -> d.unidadesQueFaltan() + " x " + d.getProducto().getNombre()).collect(Collectors.joining(", ")));
            double monto = redondear(faltan.stream().mapToDouble(d -> d.unidadesQueFaltan() * d.getPrecioUnitario()).sum());

            if (pedido.getEstado() == EstadoPedido.PENDIENTE) {
                faltan.forEach(d -> d.setCantidad(d.unidadesPreparadas()));
                pedido.getDetalles().removeIf(d -> d.getCantidad() == 0);
                pedido.setTotal(redondear(pedido.getTotal() - monto));
            } else {
                pedido.setMontoFaltante(monto);
            }
        }
        pedido.getDetalles().forEach(d -> d.setEnMayorista(false));
        pedido.setPreparadoEn(LocalDateTime.now());
    }

    public void reabrir(Long pedidoId) {
        pedidoActivo(pedidoId).volverAPreparar();
    }

    /** El pedido vuelve a figurar como nuevo. No cambia si está pago ni sus productos. */
    public void cancelar(Long pedidoId) {
        Pedido pedido = pedidoActivo(pedidoId);
        pedido.volverAPreparar();
        pedido.getDetalles().forEach(d -> {
            d.setCantidadPreparada(0);
            d.setEnMayorista(false);
        });
    }

    // ---------- Lista de varios pedidos ----------

    public void cambiarCompra(Long productoId, CambioCompra cambio) {
        Negocio negocio = negocio();
        int cantidad = cambio.cantidad() == null ? 0 : cambio.cantidad();
        if (cantidad < 0 || (cambio.costo() != null && cambio.costo() <= 0)) {
            throw new IllegalStateException("Revisá la cantidad y el costo: tienen que ser mayores a cero.");
        }
        Producto producto = productoRepository.findByIdAndNegocioId(productoId, negocio.getId())
                .orElseThrow(() -> new IllegalStateException("Ese producto ya no existe."));

        Optional<ItemCompraMayorista> existente = compraRepository.findByNegocioIdAndProductoId(negocio.getId(), productoId);
        if (cantidad == 0 && cambio.costo() == null) {
            existente.ifPresent(compraRepository::delete);
            return;
        }
        ItemCompraMayorista item = existente.orElseGet(ItemCompraMayorista::new);
        item.setNegocio(negocio);
        item.setProducto(producto);
        item.setCantidad(cantidad);
        item.setCosto(cambio.costo());
        compraRepository.save(item);
    }

    /**
     * Reparte lo juntado entre los pedidos, primero los más viejos. Si se compró en el mayorista, además
     * actualiza costos y stock. En el propio local no: la mercadería ya estaba cargada, con su costo.
     */
    public CompraTerminada terminarCompra(boolean enMiLocal, String authHeader) {
        Usuario usuario = authService.obtenerUsuarioDelToken(authHeader);
        Negocio negocio = usuario.getNegocio();

        List<ItemCompraMayorista> compra = compraRepository.buscarCompraConBloqueo(negocio.getId());
        List<ItemCompraMayorista> comprados = compra.stream().filter(i -> i.getCantidad() > 0).toList();
        if (comprados.isEmpty()) throw new IllegalStateException("Todavía no juntaste ningún producto.");
        if (!enMiLocal) comprados.stream().filter(i -> i.getCosto() == null).findFirst().ifPresent(i -> {
            throw new IllegalStateException("Falta el costo de " + i.getProducto().getNombre() + ".");
        });

        // Se bloquean siempre en el mismo orden y se reparten por antigüedad
        List<Pedido> pedidos = pedidoRepository.idsParaPreparar(negocio.getId()).stream().sorted()
                .map(id -> pedidoRepository.buscarConBloqueo(id, negocio.getId()).orElseThrow())
                .filter(PickingService::seEstaPreparando)
                .sorted(Comparator.comparing(Pedido::getFechaPedido))
                .toList();

        LocalDateTime ahora = LocalDateTime.now();
        Map<Pedido, List<Renglon>> reparto = new IdentityHashMap<>();
        List<Renglon> sobrantes = new ArrayList<>();

        for (ItemCompraMayorista item : comprados) {
            Producto producto = item.getProducto();
            int quedan = item.getCantidad();
            for (Pedido pedido : pedidos) {
                for (DetallePedido detalle : pedido.getDetalles()) {
                    if (!detalle.getProducto().getId().equals(producto.getId()) || !Boolean.TRUE.equals(detalle.getEnMayorista())) continue;
                    int van = Math.min(quedan, detalle.unidadesQueFaltan());
                    if (van == 0) continue;
                    if (enMiLocal) detalle.setCantidadPreparada(detalle.unidadesPreparadas() + van);
                    else detalle.sumarComprado(van, item.getCosto());
                    quedan -= van;
                    reparto.computeIfAbsent(pedido, p -> new ArrayList<>()).add(new Renglon(producto.getNombre(), van));
                }
            }
            if (quedan > 0) sobrantes.add(new Renglon(producto.getNombre(), quedan));
            if (!enMiLocal) ingresar(producto, item, usuario, ahora);
        }

        pedidos.stream().filter(reparto::containsKey)
                .filter(p -> p.getDetalles().stream().allMatch(d -> d.unidadesQueFaltan() == 0))
                .forEach(p -> p.setPreparadoEn(ahora));
        compraRepository.deleteAll(compra);

        return new CompraTerminada(
                enMiLocal ? 0 : redondear(comprados.stream().mapToDouble(i -> i.getCantidad() * i.getCosto()).sum()),
                pedidos.stream().filter(reparto::containsKey)
                        .map(p -> new PedidoRepartido(p.getId(), nombreCliente(p), p.getPreparadoEn() != null, reparto.get(p))).toList(),
                sobrantes);
    }

    // Igual que un ingreso de mercadería: si había stock, el costo se promedia
    private void ingresar(Producto producto, ItemCompraMayorista item, Usuario usuario, LocalDateTime fecha) {
        // Se vuelve a leer con bloqueo por si justo se vendió uno
        entityManager.refresh(producto, LockModeType.PESSIMISTIC_WRITE);
        double costo = item.getCosto();

        if (Boolean.TRUE.equals(producto.getControlarStock())) {
            int stock = producto.getStock() == null ? 0 : producto.getStock();
            int enEstante = Math.max(0, stock); // negativo: vendido sin tenerlo, no pesa en el promedio
            Double costoAnterior = producto.getPpp();
            if (enEstante > 0 && costoAnterior != null && costoAnterior > 0) {
                costo = (enEstante * costoAnterior + item.getCantidad() * costo) / (enEstante + item.getCantidad());
            }
            producto.setStock(stock + item.getCantidad());
        }
        producto.setPpp(redondear(costo));

        MovimientoStock ingreso = new MovimientoStock();
        ingreso.setFecha(fecha);
        ingreso.setProducto(producto);
        ingreso.setCantidad(item.getCantidad());
        ingreso.setTipo(TipoMovimientoStock.COMPRA_PROVEEDOR);
        ingreso.setUsuario(usuario);
        ingreso.setNegocio(usuario.getNegocio());
        ingreso.setDetalle("Compra en el mayorista para pedidos online, a $" + item.getCosto() + " c/u");
        movimientoStockRepository.save(ingreso);
    }

    // ---------- Cambios acordados con el cliente ----------

    public void agregar(Long pedidoId, ProductoElegido elegido, String authHeader) {
        Pedido pedido = pedidoEnPreparacion(pedidoId);
        Producto producto = buscarProducto(elegido.productoId());
        DetallePedido nuevo = sumarRenglon(pedido, producto, cantidadValida(elegido), producto.precioVigente(), authHeader);
        nuevo.setAgregado(true);
    }

    /** Cambia por otro producto las unidades que todavía no se juntaron. */
    public void reemplazar(Long pedidoId, Long itemId, ProductoElegido elegido, String authHeader) {
        Pedido pedido = pedidoEnPreparacion(pedidoId);
        DetallePedido original = buscarItem(pedido, itemId);
        int cantidad = cantidadValida(elegido);
        if (cantidad > original.unidadesQueFaltan()) {
            throw new IllegalStateException("De " + original.getProducto().getNombre() + " quedan "
                    + original.unidadesQueFaltan() + " sin juntar: no se pueden reemplazar más.");
        }
        Producto producto = buscarProducto(elegido.productoId());
        if (producto.getId().equals(original.getProducto().getId())) {
            throw new IllegalStateException("Elegiste el mismo producto.");
        }

        DetallePedido nuevo = sumarRenglon(pedido, producto, cantidad,
                Boolean.TRUE.equals(elegido.mismoPrecio()) ? original.getPrecioUnitario() : producto.precioVigente(), authHeader);
        nuevo.setEnMayorista(original.getEnMayorista()); // sigue en la misma lista que el que reemplaza
        if (original.getReemplazaAId() != null || Boolean.TRUE.equals(original.getAgregado())) {
            // Reemplazo de un reemplazo: lo que cuenta es lo que había pedido el cliente
            nuevo.setAgregado(original.getAgregado());
            nuevo.setReemplazaAId(original.getReemplazaAId());
            nuevo.setReemplazaANombre(original.getReemplazaANombre());
            nuevo.setReemplazaAPrecio(original.getReemplazaAPrecio());
        } else {
            nuevo.setReemplazaAId(original.getProducto().getId());
            nuevo.setReemplazaANombre(original.getProducto().getNombre());
            nuevo.setReemplazaAPrecio(original.getPrecioUnitario());
        }
        sacarUnidades(pedido, original, cantidad, authHeader);
    }

    /** Saca un producto agregado, o vuelve al original si era un reemplazo. */
    public void deshacer(Long pedidoId, Long itemId, String authHeader) {
        Pedido pedido = pedidoEnPreparacion(pedidoId);
        DetallePedido item = buscarItem(pedido, itemId);
        Long originalId = item.getReemplazaAId();
        if (originalId == null && !Boolean.TRUE.equals(item.getAgregado())) {
            throw new IllegalStateException("Este producto lo pidió el cliente: si no lo conseguís, cerrá el pedido con faltantes.");
        }

        if (originalId != null) {
            Producto original = buscarProducto(originalId);
            Optional<DetallePedido> renglon = pedido.getDetalles().stream()
                    .filter(d -> d.getProducto().getId().equals(originalId) && d.getReemplazaAId() == null
                            && !Boolean.TRUE.equals(d.getAgregado()) && d.getPrecioUnitario().equals(item.getReemplazaAPrecio()))
                    .findFirst();
            if (renglon.isPresent()) {
                renglon.get().setCantidad(renglon.get().getCantidad() + item.getCantidad());
                registrarUnidades(pedido, original, item.getCantidad(), item.getReemplazaAPrecio(), authHeader);
            } else {
                sumarRenglon(pedido, original, item.getCantidad(), item.getReemplazaAPrecio(), authHeader)
                        .setEnMayorista(item.getEnMayorista());
            }
        }
        sacarUnidades(pedido, item, item.getCantidad(), authHeader);
    }

    private DetallePedido sumarRenglon(Pedido pedido, Producto producto, int cantidad, double precio, String authHeader) {
        DetallePedido nuevo = new DetallePedido();
        nuevo.setProducto(producto);
        nuevo.setCantidad(cantidad);
        nuevo.setPrecioUnitario(precio);
        nuevo.setNegocio(pedido.getNegocio());
        nuevo.guardarCosto();
        pedido.addDetalle(nuevo);
        registrarUnidades(pedido, producto, cantidad, precio, authHeader);
        return nuevo;
    }

    private void sacarUnidades(Pedido pedido, DetallePedido item, int cantidad, String authHeader) {
        if (cantidad == item.getCantidad()) pedido.getDetalles().remove(item);
        else item.setCantidad(item.getCantidad() - cantidad);
        registrarUnidades(pedido, item.getProducto(), -cantidad, item.getPrecioUnitario(), authHeader);
    }

    // Total y stock de lo que entra (positivo) o sale (negativo) del pedido. Si ya está pago, el stock se
    // había descontado al cobrar, así que se corrige acá, y la diferencia de plata queda anotada.
    private void registrarUnidades(Pedido pedido, Producto producto, int cantidad, double precio, String authHeader) {
        double monto = cantidad * precio;
        pedido.setTotal(redondear(pedido.getTotal() + monto));
        if (pedido.getEstado() != EstadoPedido.PAGADO) return;

        double ajuste = pedido.getAjusteCobro() == null ? 0 : pedido.getAjusteCobro();
        pedido.setAjusteCobro(redondear(ajuste + monto));

        // Puede quedar en negativo si se está comprando: se compensa al terminar la compra
        productoRepository.descontarStockVendido(producto.getId(), cantidad);
        MovimientoStock movimiento = new MovimientoStock();
        movimiento.setFecha(LocalDateTime.now());
        movimiento.setProducto(producto);
        movimiento.setCantidad(-cantidad);
        movimiento.setTipo(cantidad > 0 ? TipoMovimientoStock.VENTA : TipoMovimientoStock.DEVOLUCION_CLIENTE);
        movimiento.setUsuario(authService.obtenerUsuarioDelToken(authHeader));
        movimiento.setNegocio(pedido.getNegocio());
        movimiento.setDetalle((cantidad > 0 ? "Entró" : "Salió") + " por un cambio en el pedido #" + pedido.getId());
        movimientoStockRepository.save(movimiento);
    }

    private static int cantidadValida(ProductoElegido elegido) {
        if (elegido.cantidad() == null || elegido.cantidad() < 1) throw new IllegalStateException("Elegí al menos una unidad.");
        return elegido.cantidad();
    }

    private static DetallePedido buscarItem(Pedido pedido, Long itemId) {
        return pedido.getDetalles().stream().filter(d -> d.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Ese producto ya no está en el pedido."));
    }

    private Producto buscarProducto(Long id) {
        return productoRepository.findByIdAndNegocioId(id, negocio().getId())
                .orElseThrow(() -> new IllegalStateException("Ese producto ya no existe."));
    }

    // ---------- Ayudas ----------

    private Pedido pedidoActivo(Long id) {
        return pedidoRepository.buscarConBloqueo(id, negocio().getId())
                .filter(PickingService::seTieneQueEntregar)
                .orElseThrow(() -> new IllegalStateException("El pedido #" + id + " ya se entregó o se canceló."));
    }

    private Pedido pedidoEnPreparacion(Long id) {
        Pedido pedido = pedidoActivo(id);
        if (pedido.getPreparadoEn() != null) {
            throw new IllegalStateException("El pedido #" + id + " ya está listo. Para cambiarlo, volvé a prepararlo.");
        }
        return pedido;
    }

    // La misma condición que PedidoRepository.PARA_PREPARAR
    private static boolean seTieneQueEntregar(Pedido p) {
        return p.getCajaId() == null && (p.getEstado() == EstadoPedido.PAGADO
                || (p.getEstado() == EstadoPedido.PENDIENTE && p.getMetodoPago() != MetodoPago.MERCADO_PAGO));
    }

    private static boolean seEstaPreparando(Pedido p) {
        return seTieneQueEntregar(p) && p.getPreparadoEn() == null;
    }

    private static PedidoParaPreparar convertir(Pedido p) {
        return new PedidoParaPreparar(p.getId(), p.getFechaPedido(), nombreCliente(p),
                p.getUsuario() == null ? null : p.getUsuario().getTelefono(), p.getMensaje(), p.getEstado().name(),
                p.getMetodoPago().name(), p.getTotal(), p.getAlertaPago() != null,
                p.getPreparadoEn(), p.getFaltantes(), p.getMontoFaltante(), p.getAjusteCobro(),
                p.getDetalles().stream().sorted(Comparator.comparing(DetallePedido::getId))
                        .map(d -> new Item(d.getId(), convertir(d.getProducto()), d.getCantidad(), d.unidadesPreparadas(),
                                Boolean.TRUE.equals(d.getEnMayorista()), d.getPrecioUnitario(),
                                Boolean.TRUE.equals(d.getAgregado()), d.getReemplazaANombre())).toList());
    }

    private static ProductoPicking convertir(Producto p) {
        return new ProductoPicking(p.getId(), p.getNombre(), p.getCodigoBarra(), p.getImagenUrl(),
                p.getPpp() != null && p.getPpp() > 0 ? p.getPpp() : null, Boolean.TRUE.equals(p.getControlarStock()));
    }

    private static String nombreCliente(Pedido p) {
        if (p.getUsuario() == null) return "Consumidor final";
        return ((p.getUsuario().getNombre() == null ? "" : p.getUsuario().getNombre()) + " "
                + (p.getUsuario().getApellido() == null ? "" : p.getUsuario().getApellido())).trim();
    }

    private static double redondear(double n) {
        return Math.round(n * 100) / 100.0;
    }

    private Negocio negocio() {
        return authService.obtenerNegocioDelUsuarioActual();
    }
}
