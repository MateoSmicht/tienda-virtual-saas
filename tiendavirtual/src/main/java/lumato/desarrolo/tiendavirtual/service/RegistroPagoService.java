package lumato.desarrolo.tiendavirtual.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import lumato.desarrolo.tiendavirtual.dto.PagoMercadoPago;
import lumato.desarrolo.tiendavirtual.model.DetallePedido;
import lumato.desarrolo.tiendavirtual.model.MovimientoStock;
import lumato.desarrolo.tiendavirtual.model.Pedido;
import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.model.Usuario;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoCaja;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.TipoMovimientoStock;
import lumato.desarrolo.tiendavirtual.repository.CajaRepository;
import lumato.desarrolo.tiendavirtual.repository.MovimientoStockRepository;
import lumato.desarrolo.tiendavirtual.repository.PedidoRepository;
import lumato.desarrolo.tiendavirtual.repository.ProductoRepository;
import lumato.desarrolo.tiendavirtual.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Aplica sobre el pedido lo que informa Mercado Pago. Cada método toma el pedido con bloqueo:
 * aunque lleguen varios avisos del mismo pago a la vez, se procesan de a uno y el stock baja una sola vez.
 */
@Service
public class RegistroPagoService {

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private MovimientoStockRepository movimientoStockRepository;

    @Autowired
    private CajaRepository cajaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    /** Devuelve el pedido solo si este aviso lo acaba de pasar a PAGADO. */
    @Transactional
    public Optional<Pedido> registrar(PagoMercadoPago pago, Long negocioId) {
        if (pago.referencia() == null) return Optional.empty();

        Pedido pedido = pedidoRepository.buscarPorReferenciaConBloqueo(pago.referencia(), negocioId).orElse(null);
        if (pedido == null) {
            System.out.println("ℹ️ Pago " + pago.id() + " ignorado: no corresponde a un pedido de la tienda " + negocioId);
            return Optional.empty();
        }

        releer(pedido);

        if (pago.aprobado()) return registrarAprobado(pedido, pago);

        switch (pago.estado() == null ? "" : pago.estado()) {
            case "refunded" -> alertarPagoRevertido(pedido, pago,
                    "fue devuelto al cliente. Si corresponde, cancelá el pedido para recuperar el stock");
            case "charged_back" -> alertarPagoRevertido(pedido, pago,
                    "tiene un contracargo: el cliente lo desconoció. Revisalo en Mercado Pago");
            case "in_mediation" -> alertarPagoRevertido(pedido, pago,
                    "tiene un reclamo abierto. Respondelo en Mercado Pago");
            default -> { /* pendiente o rechazado: el pedido no cambia */ }
        }
        return Optional.empty();
    }

    private Optional<Pedido> registrarAprobado(Pedido pedido, PagoMercadoPago pago) {
        if (pago.id().equals(pedido.getMpPaymentId())) {
            if ("partially_refunded".equals(pago.detalle())) {
                alertar(pedido, "El pago " + pago.id() + " tiene una devolución parcial.");
            }
            return Optional.empty(); // aviso repetido
        }
        if (pedido.getMpPaymentId() != null) {
            alertar(pedido, "El cliente pagó más de una vez: revisá y devolvé el pago " + pago.id() + ".");
            return Optional.empty();
        }

        pedido.setMpPaymentId(pago.id());

        BigDecimal total = BigDecimal.valueOf(pedido.getTotal());
        boolean montoCorrecto = pago.monto() != null && pago.monto().compareTo(total) == 0
                && (pago.moneda() == null || "ARS".equals(pago.moneda()));
        if (!montoCorrecto) {
            alertar(pedido, "Se cobraron $" + pago.monto() + " pero el pedido es de $" + total
                    + ". Revisá la diferencia antes de entregarlo.");
            return Optional.empty();
        }

        if (pedido.getEstado() == EstadoPedido.CANCELADO) {
            alertar(pedido, "El cliente pagó este pedido cuando ya estaba cancelado. Pasalo a PAGADO para entregarlo "
                    + "o devolvé el pago " + pago.id() + " desde Mercado Pago.");
            return Optional.empty();
        }
        // Ya lo habían marcado a mano como pagado o entregado: el stock ya se descontó
        if (pedido.getEstado() != EstadoPedido.PENDIENTE) return Optional.empty();

        descontarStock(pedido);
        pedido.setEstado(EstadoPedido.PAGADO);
        sumarACajaYaCerrada(pedido);
        pedido.getNegocio().getNombre(); // se carga acá porque el mail se arma fuera de la transacción
        System.out.println("✅ Pedido #" + pedido.getId() + " PAGADO por Mercado Pago (pago " + pago.id() + ")");
        return Optional.of(pedido);
    }

    // Si pagó el link cuando el turno ya estaba cerrado, el resumen de ese turno se actualiza
    private void sumarACajaYaCerrada(Pedido pedido) {
        if (pedido.getCajaId() == null) return;
        cajaRepository.findById(pedido.getCajaId())
                .filter(caja -> caja.getEstadoCaja() == EstadoCaja.CERRADA)
                .ifPresent(caja -> {
                    double anterior = caja.getTotalMercadoPago() != null ? caja.getTotalMercadoPago() : 0.0;
                    caja.setTotalMercadoPago(anterior + pedido.getTotal());
                });
    }

    /** Cancela un pedido vencido, salvo que mientras tanto se haya pagado o cambiado de estado. */
    @Transactional
    public void cancelarPorVencimiento(Long pedidoId, Long negocioId, String alerta) {
        pedidoRepository.buscarConBloqueo(pedidoId, negocioId)
                .map(this::releer)
                .filter(p -> p.getEstado() == EstadoPedido.PENDIENTE && p.getMpPaymentId() == null)
                .ifPresent(p -> {
                    p.setEstado(EstadoPedido.CANCELADO);
                    if (alerta != null) alertar(p, alerta);
                    System.out.println("Sistema: pedido web #" + pedidoId + " cancelado por falta de pago.");
                });
    }

    // Si el pedido ya estaba cargado en memoria, la consulta con bloqueo devuelve esa copia, que puede
    // haber quedado vieja mientras se esperaba el turno
    private Pedido releer(Pedido pedido) {
        entityManager.refresh(pedido, LockModeType.PESSIMISTIC_WRITE);
        return pedido;
    }

    // La plata ya se cobró, así que la venta se registra siempre. Si no alcanza, el stock queda negativo
    // (lo que se debe) y se avisa; así cancelar el pedido después devuelve la cantidad exacta.
    private void descontarStock(Pedido pedido) {
        // Siempre en el mismo orden, para que dos pedidos con los mismos productos no se traben entre sí
        List<DetallePedido> detalles = pedido.getDetalles().stream()
                .sorted(Comparator.comparing((DetallePedido d) -> d.getProducto().getId()))
                .toList();

        // En una venta de mostrador sin cliente, el movimiento queda a nombre del cajero
        Usuario responsable = pedido.getUsuario() != null ? pedido.getUsuario()
                : cajaRepository.findById(pedido.getCajaId())
                        .flatMap(caja -> usuarioRepository.findById(caja.getIdUsuario())).orElseThrow();

        for (DetallePedido detalle : detalles) {
            Producto producto = detalle.getProducto();
            boolean controla = productoRepository.descontarStockVendido(producto.getId(), detalle.getCantidad()) > 0;
            if (controla && productoRepository.obtenerStock(producto.getId()) < 0) {
                alertar(pedido, "No hay stock suficiente de \"" + producto.getNombre()
                        + "\". Conseguilo o coordiná con el cliente.");
            }

            MovimientoStock egreso = new MovimientoStock();
            egreso.setFecha(LocalDateTime.now());
            egreso.setProducto(producto);
            egreso.setCantidad(-detalle.getCantidad());
            egreso.setTipo(TipoMovimientoStock.VENTA);
            egreso.setUsuario(responsable);
            egreso.setNegocio(pedido.getNegocio());
            egreso.setDetalle("Venta online pagada con Mercado Pago. Pedido #" + pedido.getId());
            movimientoStockRepository.save(egreso);
        }
    }

    private void alertarPagoRevertido(Pedido pedido, PagoMercadoPago pago, String texto) {
        if (pedido.getMpPaymentId() == null) pedido.setMpPaymentId(pago.id());
        alertar(pedido, "El pago " + pago.id() + " " + texto + ".");
    }

    private void alertar(Pedido pedido, String texto) {
        String actual = pedido.getAlertaPago();
        if (actual != null && actual.contains(texto)) return;
        pedido.setAlertaPago(actual == null ? texto : actual + "\n" + texto);
        System.err.println("⚠️ Pedido #" + pedido.getId() + ": " + texto);
    }
}
