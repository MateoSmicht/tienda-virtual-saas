package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.dto.*;
import lumato.desarrolo.tiendavirtual.exception.StockInsuficienteException;
import lumato.desarrolo.tiendavirtual.model.*;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.MetodoPago;
import lumato.desarrolo.tiendavirtual.model.enums.TipoMovimientoStock;
import lumato.desarrolo.tiendavirtual.repository.MovimientoStockRepository;
import lumato.desarrolo.tiendavirtual.repository.PedidoRepository;
import lumato.desarrolo.tiendavirtual.repository.ProductoRepository;
import lumato.desarrolo.tiendavirtual.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PAGADO;
import static lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PENDIENTE;

@Service
public class PedidoServiceImp implements PedidoService {

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ProductoService productoService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private MercadoPagoService mercadoPagoService;

    @Autowired
    private CajaService cajaService;

    @Autowired
    private AuthService authService;

    @Autowired
    private MovimientoStockRepository movimientoStockRepository;

    @Autowired
    private ProductoRepository productoRepository; // Lo inyectamos para guardar el stock devuelto

    @Override
    @Transactional
    public PedidoResponseDTO procesarNuevaCompra(PedidoRequestDTO request, String authHeader) {
        return procesarNuevaCompra(request, authHeader, null);
    }

    @Override
    @Transactional
    public PedidoResponseDTO procesarNuevaCompra(PedidoRequestDTO request, String authHeader, String origin) {

        Usuario ejecutorCompra = authService.obtenerUsuarioDelToken(authHeader);
        Negocio negocioActual = ejecutorCompra.getNegocio();

        // Respaldo multi-tenant: Si el usuario registrado previamente no tenía negocio asociado,
        // lo detectamos a partir de los productos que está comprando y lo persistimos.
        if (negocioActual == null && request.getItems() != null && !request.getItems().isEmpty()) {
            Producto primerProd = productoService.obtenerPorId(request.getItems().get(0).getProductoId());
            if (primerProd != null && primerProd.getNegocio() != null) {
                negocioActual = primerProd.getNegocio();
                ejecutorCompra.setNegocio(negocioActual);
                try {
                    usuarioRepository.save(ejecutorCompra);
                } catch (Exception ex) {
                    System.err.println("No se pudo actualizar negocio en usuario: " + ex.getMessage());
                }
            }
        }

        if (negocioActual == null) {
            throw new IllegalStateException("No se pudo determinar el negocio para procesar el pedido.");
        }
        final Negocio negocioFinal = negocioActual;
        Usuario cliente = null;
        Long cajeroId = null;

        if (ejecutorCompra.getRol().name().equals("ADMIN") || ejecutorCompra.getRol().name().equals("CAJERO")) {
            cajeroId = ejecutorCompra.getId();
            if (request.getUsuarioId() != null) {
                // SEGURIDAD MULTI-TENANT: el cliente debe ser de esta misma tienda
                cliente = usuarioRepository.findByIdAndNegocioId(request.getUsuarioId(), negocioActual.getId())
                        .orElseThrow(() -> new IllegalStateException("El cliente seleccionado no pertenece a esta tienda."));
            }
        } else {
            cliente = ejecutorCompra;
        }

        Pedido pedido = new Pedido();
        pedido.setUsuario(cliente);
        pedido.setMetodoPago(request.getMetodoPago());
        pedido.setNegocio(negocioActual);
        pedido.setMensaje(request.getMensaje());

        if (cajeroId != null) {
            Caja cajaActual = cajaService.obtenerCajaActual(authHeader);
            if (cajaActual == null) {
                throw new IllegalStateException("Error: No tenés una caja abierta para facturar.");
            }
            pedido.setCajaId(cajaActual.getId());
        } else {
            pedido.setCajaId(null);
        }

        Double totalPedido = 0.0;

        // Validación en servidor (además de @Valid en el controlador): nada de cantidades 0 o negativas
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new IllegalStateException("El pedido no tiene productos.");
        }

        for (ItemCarritoDTO item : request.getItems()) {
            if (item.getProductoId() == null || item.getCantidad() == null || item.getCantidad() < 1) {
                throw new IllegalStateException("Cantidad inválida en el pedido.");
            }

            Producto productoActualizado = productoService.obtenerPorId(item.getProductoId());

            // SEGURIDAD MULTI-TENANT: no se pueden mezclar productos de otra tienda
            if (productoActualizado == null || productoActualizado.getNegocio() == null
                    || !productoActualizado.getNegocio().getId().equals(negocioFinal.getId())) {
                throw new IllegalStateException("Uno de los productos no pertenece a esta tienda.");
            }

            Boolean controla = (productoActualizado.getControlarStock() != null) ? productoActualizado.getControlarStock() : false;
            if (controla) {
                Integer stockActual = (productoActualizado.getStock() != null) ? productoActualizado.getStock() : 0;
                if (stockActual < item.getCantidad()) {
                    throw new StockInsuficienteException("No hay stock suficiente para crear el pedido de: " + productoActualizado.getNombre());
                }
            }

            Double precioACobrar = productoActualizado.getPrecio();
            boolean ofertaVigente = Boolean.TRUE.equals(productoActualizado.getEsOferta())
                    && productoActualizado.getPrecioOferta() != null
                    && (productoActualizado.getFechaFinOferta() == null
                        || productoActualizado.getFechaFinOferta().isAfter(LocalDateTime.now(ZoneOffset.UTC)));
            if (ofertaVigente) {
                precioACobrar = productoActualizado.getPrecioOferta();
            }

            DetallePedido detalle = new DetallePedido();
            detalle.setProducto(productoActualizado);
            detalle.setCantidad(item.getCantidad());
            detalle.setPrecioUnitario(precioACobrar);
            detalle.guardarCosto();
            detalle.setNegocio(negocioActual);

            pedido.addDetalle(detalle);
            totalPedido += (precioACobrar * item.getCantidad());
        }

        // Cargos web (envío y servicio): solo se aplican a pedidos online (cajaId == null)
        double costoEnvioAplicado = 0.0;
        double costoServicioAplicado = 0.0;
        if (cajeroId == null) {
            if (negocioActual.getCostoEnvio() != null && negocioActual.getCostoEnvio() > 0) {
                costoEnvioAplicado = negocioActual.getCostoEnvio();
            }
            if (negocioActual.getCostoServicio() != null && negocioActual.getCostoServicio() > 0) {
                costoServicioAplicado = negocioActual.getCostoServicio();
            }
        }
        pedido.setCostoEnvio(costoEnvioAplicado);
        pedido.setCostoServicio(costoServicioAplicado);
        totalPedido += costoEnvioAplicado + costoServicioAplicado;
        totalPedido = Math.round(totalPedido * 100.0) / 100.0;

        pedido.setEstado(estadoInicial(ejecutorCompra, request.getMetodoPago()));
        pedido.setTotal(totalPedido);
        Pedido pedidoGuardado = pedidoRepository.save(pedido);

        if (pedidoGuardado.getCajaId() != null && pedidoGuardado.getEstado() == PAGADO) {
            pedidoGuardado.getDetalles().forEach(detalle -> {
                // 1. Descontamos el stock físico en el momento
                productoService.descontarStock(detalle.getProducto().getId(), detalle.getCantidad());

                // 2. Registramos el movimiento inmutable en el Kardex
                MovimientoStock egresoVenta = new MovimientoStock();
                egresoVenta.setFecha(LocalDateTime.now());
                egresoVenta.setProducto(detalle.getProducto());
                egresoVenta.setCantidad(-detalle.getCantidad()); // Negativo explícito por ser egreso
                egresoVenta.setTipo(TipoMovimientoStock.VENTA);
                egresoVenta.setUsuario(ejecutorCompra); // El cajero que operó
                egresoVenta.setNegocio(negocioFinal);
                egresoVenta.setDetalle("Venta directa en mostrador. Pedido #" + pedidoGuardado.getId());

                movimientoStockRepository.save(egresoVenta);
            });
        }
        // =========================================================================

        PedidoResponseDTO response = new PedidoResponseDTO();
        response.setIdPedido(pedidoGuardado.getId());
        response.setEstado(pedidoGuardado.getEstado().name());
        response.setTotal(pedidoGuardado.getTotal());
        response.setCostoEnvio(pedidoGuardado.getCostoEnvio());
        response.setCostoServicio(pedidoGuardado.getCostoServicio());
        response.setMetodoPago(pedidoGuardado.getMetodoPago().name());
        response.setFecha(pedidoGuardado.getFechaPedido());

        String nombreCliente = (cliente != null) ? cliente.getNombre() : "Consumidor Final";
        response.setMensaje("¡Venta registrada con éxito a " + nombreCliente + "!");

        if (pedidoGuardado.getMetodoPago() == MetodoPago.MERCADO_PAGO) {
            // En la web el aviso al local sale recién cuando se acredita el pago. En el mostrador el cajero le pasa
            // el link al cliente, que tiene que volver a la tienda y no al panel (por eso va sin origin).
            String origenComprador = pedidoGuardado.getCajaId() == null ? origin : null;
            response.setLinkDePago(mercadoPagoService.crearLinkDePago(pedidoGuardado, origenComprador));
        } else if (pedidoGuardado.getCajaId() == null) {
            try {
                emailService.enviarAvisoDeNuevoPedido(pedidoGuardado);
            } catch (Exception e) {
                System.out.println("Error al enviar el correo: " + e.getMessage());
            }
        }

        return response;
    }
    // En el mostrador se cobra en el momento, salvo con link de Mercado Pago: queda PENDIENTE (sin tocar
    // el stock) hasta que MP confirma el pago, igual que en la web
    private EstadoPedido estadoInicial(Usuario user, MetodoPago metodoPago) {
        boolean esCajero = user.getRol().name().equals("ADMIN") || user.getRol().name().equals("CAJERO");
        if (esCajero && metodoPago != MetodoPago.MERCADO_PAGO) {
            return PAGADO;
        }
        return PENDIENTE;
    }

    public Page<Pedido> obtenerPedidosPaginadosYFiltrados(int page, int size, EstadoPedido estado, boolean soloWeb, boolean conAlerta, LocalDateTime inicio, LocalDateTime fin) {
        Pageable pageable = PageRequest.of(page, size);
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        return pedidoRepository.buscarPedidosConFiltrosMultiTenant(estado, soloWeb, conAlerta, inicio, fin, negocioId, pageable);
    }

    @Override
    public List<Pedido> obtenerTodosLosPedidos() {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        return pedidoRepository.findByNegocioId(negocioId);
    }

    @Override
    public Pedido obtenerPedidoPorId(Long id) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        return pedidoRepository.findByIdAndNegocioId(id, negocioId)
                .orElseThrow(() -> new RuntimeException("Pedido no encontrado o no tienes permiso para verlo."));
    }



    @Transactional
    @Override
    public Pedido cambiarEstadoPedido(Long id, EstadoPedido nuevoEstado, String authHeader) {

        Usuario usuarioActual = authService.obtenerUsuarioDelToken(authHeader);
        Negocio negocioActual = usuarioActual.getNegocio();
        // Con bloqueo, por si justo llega el aviso de pago de Mercado Pago
        Pedido pedido = pedidoRepository.buscarConBloqueo(id, negocioActual.getId())
                .orElseThrow(() -> new RuntimeException("Pedido no encontrado o no tienes permiso para verlo."));

        EstadoPedido estadoActual = pedido.getEstado();

        // 1. ¿El estado actual ya tenía el stock descontado?
        boolean stockYaDescontado = (estadoActual == EstadoPedido.PAGADO || estadoActual == EstadoPedido.ENTREGADO);

        // 2. ¿El nuevo estado exige que el stock esté descontado?
        boolean nuevoEstadoRequiereDescuento = (nuevoEstado == EstadoPedido.PAGADO || nuevoEstado == EstadoPedido.ENTREGADO);

        // ==========================================
        // CASO A: DESCONTAR STOCK (Avanza a Pagado/Entregado)
        // ==========================================
        if (!stockYaDescontado && nuevoEstadoRequiereDescuento) {
            System.out.println("Descontando stock. Pedido #" + id + " pasó a " + nuevoEstado);

            pedido.getDetalles().forEach(detalle -> {
                // Descontamos el stock físico
                productoService.descontarStock(detalle.getProducto().getId(), detalle.getCantidad());

                // Anotamos en el Kardex
                MovimientoStock egreso = new MovimientoStock();
                egreso.setFecha(LocalDateTime.now());
                egreso.setProducto(detalle.getProducto());
                egreso.setCantidad(-detalle.getCantidad()); // Negativo
                egreso.setTipo(TipoMovimientoStock.VENTA);
                egreso.setUsuario(usuarioActual);
                egreso.setNegocio(negocioActual);
                egreso.setDetalle("Stock descontado. Pedido #" + id + " (" + nuevoEstado + ")");
                movimientoStockRepository.save(egreso);
            });
        }

        // ==========================================
        // CASO B: DEVOLVER STOCK (Retrocede a Pendiente/Cancelado)
        // ==========================================
        if (stockYaDescontado && !nuevoEstadoRequiereDescuento) {
            System.out.println("Devolviendo stock. Pedido #" + id + " retrocedió a " + nuevoEstado);

            pedido.getDetalles().forEach(detalle -> {
                Producto producto = detalle.getProducto();

                // Sumamos el stock físico directamente
                Integer stockActual = (producto.getStock() != null) ? producto.getStock() : 0;
                producto.setStock(stockActual + detalle.getCantidad());
                productoRepository.save(producto);

                // Anotamos en el Kardex
                MovimientoStock devolucion = new MovimientoStock();
                devolucion.setFecha(LocalDateTime.now());
                devolucion.setProducto(producto);
                devolucion.setCantidad(detalle.getCantidad()); // Positivo
                devolucion.setTipo(TipoMovimientoStock.DEVOLUCION_CLIENTE);
                devolucion.setUsuario(usuarioActual);
                devolucion.setNegocio(negocioActual);
                devolucion.setDetalle("Stock devuelto. Pedido #" + id + " (" + nuevoEstado + ")");
                movimientoStockRepository.save(devolucion);
            });
        }

        // 3. Finalmente, guardamos el nuevo estado
        pedido.setEstado(nuevoEstado);
        return pedidoRepository.save(pedido);
    }

    @Override
    @Transactional
    public void eliminarPedido(Long id) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        Pedido pedido = pedidoRepository.buscarConBloqueo(id, negocioId)
                .orElseThrow(() -> new RuntimeException("Pedido no encontrado o no tienes permiso para verlo."));

        // Una venta no se borra: se anula (CANCELADO), que devuelve el stock y deja el registro
        if (pedido.getCajaId() != null) {
            throw new IllegalStateException("Las ventas del local no se eliminan. Para anularla, pasala a CANCELADO: devuelve el stock y queda registrada.");
        }
        if (pedido.getEstado() == PAGADO || pedido.getEstado() == EstadoPedido.ENTREGADO) {
            throw new IllegalStateException("Este pedido ya está cobrado. Para anularlo, pasalo a CANCELADO: devuelve el stock y queda registrado.");
        }
        if (pedido.getMpPaymentId() != null) {
            throw new IllegalStateException("Este pedido tiene un cobro de Mercado Pago y no se puede eliminar.");
        }
        if (pedido.linkDePagoVigente() != null) {
            throw new IllegalStateException("El cliente tiene un link de Mercado Pago abierto. Esperá a que pague o a que venza.");
        }
        pedidoRepository.delete(pedido);
    }

    @Override
    public List<Pedido> obtenerPedidosPorRangoDeFechas(LocalDateTime inicio, LocalDateTime fin) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        return pedidoRepository.findByFechaPedidoBetweenAndNegocioId(inicio, fin, negocioId);
    }

    @Override
    public List<Pedido> obtenerUltimos5Pedidos() {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        return pedidoRepository.findTop5ByNegocioIdOrderByFechaPedidoDesc(negocioId);
    }

    @Override
    public List<NotificacionPedidoDTO> obtenerUltimasNotificaciones() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM HH:mm");
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();

        return pedidoRepository.findTop5ByNegocioIdOrderByFechaPedidoDesc(negocioId).stream()
                .map(p -> {
                    String nombre = (p.getUsuario() != null) ? p.getUsuario().getNombre() : "Usuario";
                    Double total = (p.getTotal() != null) ? p.getTotal() : 0.0;
                    String fechaStr = (p.getFechaPedido() != null) ? p.getFechaPedido().format(formatter) : "";

                    String mensaje = "Nuevo pedido de " + nombre + " monto total: $" + total;

                    return new NotificacionPedidoDTO(p.getId(), mensaje, fechaStr);
                })
                .toList();
    }

    @Override
    public List<Pedido> obtenerPedidosDeUsuario(Long usuarioId) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        // Nos aseguramos de que traiga los pedidos de ESE usuario y de ESTE negocio en particular.
        return pedidoRepository.findByUsuarioIdAndNegocioIdOrderByFechaPedidoDesc(usuarioId, negocioId);
    }


    @Override
    @Transactional(readOnly = true)
    public Page<PedidoResponseDTO> obtenerHistorialDTOPaginado(Long usuarioId, int page, int size) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        Pageable pageable = PageRequest.of(page, size);

        Page<Pedido> misPedidosPage = pedidoRepository.findByUsuarioIdAndNegocioIdOrderByFechaPedidoDesc(usuarioId, negocioId, pageable);

        return misPedidosPage.map(this::convertirAPedidoDTO);
    }

    private void validarQueSePuedeEditar(Pedido pedido) {
        if (pedido.getEstado() != EstadoPedido.PENDIENTE) {
            throw new IllegalStateException("Para modificar los productos, primero debes pasar el pedido a estado PENDIENTE.");
        }
        // El link ya tiene el monto fijado: si cambia el total, el cliente pagaría otro importe
        if (pedido.linkDePagoVigente() != null) {
            throw new IllegalStateException("El cliente tiene un link de Mercado Pago abierto por este total. Esperá a que pague o a que venza.");
        }
    }

    private void recalcularTotal(Pedido pedido) {
        double subtotalProductos = pedido.getDetalles().stream()
                .mapToDouble(d -> d.getCantidad() * d.getPrecioUnitario())
                .sum();
        double extras = (pedido.getCostoEnvio() != null ? pedido.getCostoEnvio() : 0.0)
                + (pedido.getCostoServicio() != null ? pedido.getCostoServicio() : 0.0);
        pedido.setTotal(Math.round((subtotalProductos + extras) * 100.0) / 100.0); // Redondeo a 2 decimales
    }



    @Override
    @Transactional
    public Pedido eliminarItemYRecalcular(Long pedidoId, Long productoId) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();

        Pedido pedido = pedidoRepository.findByIdAndNegocioId(pedidoId, negocioId)
                .orElseThrow(() -> new RuntimeException("Pedido no encontrado."));

        // 🔥 REGLA DE ORO: Solo se edita si está PENDIENTE
        validarQueSePuedeEditar(pedido);

        boolean removido = pedido.getDetalles().removeIf(detalle -> detalle.getProducto().getId().equals(productoId));

        if (!removido) {
            throw new RuntimeException("El producto no existe en este pedido.");
        }

        recalcularTotal(pedido);
        return pedidoRepository.save(pedido);
    }

    @Override
    @Transactional
    public Pedido modificarCantidadYRecalcular(Long pedidoId, Long productoId, Integer nuevaCantidad) {
        if (nuevaCantidad <= 0) {
            return eliminarItemYRecalcular(pedidoId, productoId);
        }

        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();

        Pedido pedido = pedidoRepository.findByIdAndNegocioId(pedidoId, negocioId)
                .orElseThrow(() -> new RuntimeException("Pedido no encontrado."));

        // 🔥 REGLA DE ORO: Solo se edita si está PENDIENTE
        validarQueSePuedeEditar(pedido);

        pedido.getDetalles().stream()
                .filter(detalle -> detalle.getProducto().getId().equals(productoId))
                .findFirst()
                .ifPresentOrElse(
                        detalle -> detalle.setCantidad(nuevaCantidad),
                        () -> { throw new RuntimeException("El producto no existe."); }
                );
        pedido.volverAPreparar();

        recalcularTotal(pedido);
        return pedidoRepository.save(pedido);
    }

    @Transactional
    @Override
    public Pedido agregarItemYRecalcular(Long pedidoId, Long productoId, Integer cantidadSuma) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();

        Pedido pedido = pedidoRepository.findByIdAndNegocioId(pedidoId, negocioId)
                .orElseThrow(() -> new RuntimeException("Pedido no encontrado."));

        if (cantidadSuma == null || cantidadSuma < 1) {
            throw new IllegalStateException("La cantidad a agregar debe ser al menos 1.");
        }

        // 🔥 REGLA DE ORO: Solo se edita si está PENDIENTE
        validarQueSePuedeEditar(pedido);

        Optional<DetallePedido> detalleExistente = pedido.getDetalles().stream()
                .filter(d -> d.getProducto().getId().equals(productoId))
                .findFirst();

        if (detalleExistente.isPresent()) {
            DetallePedido detalle = detalleExistente.get();
            detalle.setCantidad(detalle.getCantidad() + cantidadSuma);
        } else {
            // SEGURIDAD MULTI-TENANT: solo productos de la misma tienda del pedido
            Producto producto = productoRepository.findByIdAndNegocioId(productoId, negocioId)
                    .orElseThrow(() -> new RuntimeException("Producto no encontrado."));

            DetallePedido nuevoDetalle = new DetallePedido();
            nuevoDetalle.setPedido(pedido);
            nuevoDetalle.setProducto(producto);
            nuevoDetalle.setCantidad(cantidadSuma);
            nuevoDetalle.setPrecioUnitario(producto.getEsOferta() ? producto.getPrecioOferta() : producto.getPrecio());
            nuevoDetalle.setNegocio(pedido.getNegocio());
            nuevoDetalle.guardarCosto();

            pedido.getDetalles().add(nuevoDetalle);
        }
        pedido.volverAPreparar();

        recalcularTotal(pedido);
        return pedidoRepository.save(pedido);
    }

    // ========================================================
    // MÉTODO AYUDANTE: Convierte Entidad -> DTO
    // ========================================================
    private PedidoResponseDTO convertirAPedidoDTO(Pedido pedido) {
        PedidoResponseDTO dto = new PedidoResponseDTO();

        dto.setIdPedido(pedido.getId());
        dto.setEstado(pedido.getEstado() != null ? pedido.getEstado().name() : "PENDIENTE");
        dto.setTotal(pedido.getTotal());
        dto.setCostoEnvio(pedido.getCostoEnvio() != null ? pedido.getCostoEnvio() : 0.0);
        dto.setCostoServicio(pedido.getCostoServicio() != null ? pedido.getCostoServicio() : 0.0);
        dto.setMetodoPago(pedido.getMetodoPago() != null ? pedido.getMetodoPago().name() : "EFECTIVO");
        dto.setFecha(pedido.getFechaPedido());
        dto.setLinkDePago(pedido.linkDePagoVigente());

        // Si el pedido se hizo por caja, pasamos el ID
        if (pedido.getCajaId() != null) {
            dto.setCajaId(pedido.getCajaId());
        }

        // Mapeamos los productos del carrito
        if (pedido.getDetalles() != null) {
            List<DetallePedidoDTO> itemsDTO = pedido.getDetalles().stream().map(detalle -> {
                DetallePedidoDTO item = new DetallePedidoDTO();
                item.setCantidad(detalle.getCantidad());
                item.setPrecioUnitario(detalle.getPrecioUnitario());

                if (detalle.getProducto() != null) {
                    item.setProductoId(detalle.getProducto().getId()); // Clave para que React pueda editar
                    item.setNombreProducto(detalle.getProducto().getNombre());
                    item.setImagenUrl(detalle.getProducto().getImagenUrl());
                } else {
                    item.setNombreProducto("Producto no disponible");
                }
                return item;
            }).collect(Collectors.toList());

            dto.setItems(itemsDTO);
        }

        return dto;
    }


}
