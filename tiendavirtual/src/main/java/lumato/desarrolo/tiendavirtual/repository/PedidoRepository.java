package lumato.desarrolo.tiendavirtual.repository;

import jakarta.persistence.LockModeType;
import lumato.desarrolo.tiendavirtual.model.Pedido;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.MetodoPago;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    // ==========================================
    // MÉTODOS BÁSICOS MULTI-TENANT (Spring Data)
    // ==========================================

    List<Pedido> findByNegocioId(Long negocioId);

    Optional<Pedido> findByIdAndNegocioId(Long id, Long negocioId);

    List<Pedido> findByCajaIdAndNegocioId(Long idCaja, Long negocioId);

    List<Pedido> findByFechaPedidoBetweenAndNegocioId(LocalDateTime fechaInicio, LocalDateTime fechaFin, Long negocioId);

    List<Pedido> findByUsuarioIdAndNegocioIdOrderByFechaPedidoDesc(Long usuarioId, Long negocioId);

    List<Pedido> findTop5ByNegocioIdOrderByFechaPedidoDesc(Long negocioId);

    List<Pedido> findByEstadoAndMetodoPagoAndFechaPedidoBeforeAndNegocioId(
            EstadoPedido estado,
            MetodoPago metodoPago,
            LocalDateTime limite,
            Long negocioId
    );

    // ==========================================
    // CONSULTAS COMPLEJAS Y ESTADÍSTICAS (CON FILTRO DE NEGOCIO)
    // ==========================================

    @Query("SELECT p FROM Pedido p WHERE p.negocio.id = :negocioId " +
            "AND (:estado IS NULL OR p.estado = :estado) " +
            "AND (:soloWeb = false OR p.cajaId IS NULL) " +
            "AND (:conAlerta = false OR p.alertaPago IS NOT NULL) " +
            "AND (cast(:inicio as date) IS NULL OR p.fechaPedido >= :inicio) " +
            "AND (cast(:fin as date) IS NULL OR p.fechaPedido <= :fin) " +
            "ORDER BY p.fechaPedido DESC")
    Page<Pedido> buscarPedidosConFiltrosMultiTenant(
            @Param("estado") EstadoPedido estado,
            @Param("soloWeb") boolean soloWeb,
            @Param("conAlerta") boolean conAlerta,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            @Param("negocioId") Long negocioId,
            Pageable pageable
    );


    String COBRADO = "p.estado IN (lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PAGADO, " +
            "lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.ENTREGADO) ";

    // [id, fecha, total, método de pago, cajaId, envío, servicio]
    @Query("SELECT p.id, p.fechaPedido, p.total, p.metodoPago, p.cajaId, p.costoEnvio, p.costoServicio FROM Pedido p " +
            "WHERE p.negocio.id = :negocioId AND p.fechaPedido >= :inicio AND p.fechaPedido <= :fin AND " + COBRADO)
    List<Object[]> ventasCobradas(@Param("inicio") LocalDateTime inicio, @Param("fin") LocalDateTime fin, @Param("negocioId") Long negocioId);

    // Online sin entregar: pagados, o los que se cobran por transferencia o en efectivo.
    // Los de Mercado Pago aparecen recién cuando se acredita el pago
    String PARA_PREPARAR = "p.negocio.id = :negocioId AND p.cajaId IS NULL " +
            "AND (p.estado = lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PAGADO " +
            "OR (p.estado = lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PENDIENTE " +
            "AND p.metodoPago <> lumato.desarrolo.tiendavirtual.model.enums.MetodoPago.MERCADO_PAGO)) ";

    @Query("SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.usuario JOIN FETCH p.detalles d JOIN FETCH d.producto " +
            "WHERE " + PARA_PREPARAR + "ORDER BY p.fechaPedido")
    List<Pedido> buscarParaPreparar(@Param("negocioId") Long negocioId);

    @Query("SELECT p.id FROM Pedido p WHERE " + PARA_PREPARAR + "AND p.preparadoEn IS NULL")
    List<Long> idsParaPreparar(@Param("negocioId") Long negocioId);

    @Query("SELECT MIN(p.fechaPedido) FROM Pedido p WHERE p.negocio.id = :negocioId AND " + COBRADO)
    LocalDateTime fechaPrimeraVenta(@Param("negocioId") Long negocioId);

    @Query("SELECT COUNT(p) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.cajaId IS NULL " +
            "AND p.estado = lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PAGADO")
    long contarPedidosWebPorPreparar(@Param("negocioId") Long negocioId);

    // Los de Mercado Pago no: se confirman o se cancelan solos. [cantidad, total]
    @Query("SELECT COUNT(p), COALESCE(SUM(p.total), 0) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.cajaId IS NULL " +
            "AND p.estado = lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PENDIENTE " +
            "AND p.metodoPago <> lumato.desarrolo.tiendavirtual.model.enums.MetodoPago.MERCADO_PAGO")
    List<Object[]> pedidosWebPorCobrar(@Param("negocioId") Long negocioId);

    @Query("SELECT COUNT(p) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.alertaPago IS NOT NULL AND p.fechaPedido >= :desde " +
            "AND p.estado <> lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.ENTREGADO")
    long contarCobrosParaRevisar(@Param("desde") LocalDateTime desde, @Param("negocioId") Long negocioId);

    // ==========================================
    // MERCADO PAGO
    // ==========================================

    // Con bloqueo: quien llega segundo espera y ve el pedido ya actualizado
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pedido p WHERE p.id = :id AND p.negocio.id = :negocioId")
    Optional<Pedido> buscarConBloqueo(@Param("id") Long id, @Param("negocioId") Long negocioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pedido p WHERE p.mpReferencia = :referencia AND p.negocio.id = :negocioId")
    Optional<Pedido> buscarPorReferenciaConBloqueo(@Param("referencia") String referencia, @Param("negocioId") Long negocioId);

    @Query("SELECT p FROM Pedido p JOIN FETCH p.negocio WHERE p.id = :id AND p.usuario.id = :usuarioId AND p.metodoPago = :metodo")
    Optional<Pedido> buscarDelCliente(@Param("id") Long id, @Param("usuarioId") Long usuarioId, @Param("metodo") MetodoPago metodo);

    // Los que tienen mpPaymentId ya se cobraron: nunca se cancelan solos
    @Query("SELECT p FROM Pedido p JOIN FETCH p.negocio " +
            "WHERE p.estado = lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PENDIENTE " +
            "AND p.metodoPago = lumato.desarrolo.tiendavirtual.model.enums.MetodoPago.MERCADO_PAGO " +
            "AND (p.cajaId IS NULL OR p.mpReferencia IS NOT NULL) AND p.mpPaymentId IS NULL AND p.fechaPedido < :limite")
    List<Pedido> buscarVencidosSinPago(@Param("limite") LocalDateTime limite);

    @Query("SELECT p FROM Pedido p JOIN FETCH p.negocio " +
            "WHERE p.estado = lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PENDIENTE " +
            "AND p.mpReferencia IS NOT NULL AND p.mpPaymentId IS NULL AND p.fechaPedido >= :desde")
    List<Pedido> buscarEsperandoPago(@Param("desde") LocalDateTime desde);

    Page<Pedido> findByUsuarioIdAndNegocioIdOrderByFechaPedidoDesc(Long usuarioId, Long negocioId, Pageable pageable);
}