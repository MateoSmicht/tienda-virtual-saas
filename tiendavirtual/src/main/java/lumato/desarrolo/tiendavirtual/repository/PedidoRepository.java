package lumato.desarrolo.tiendavirtual.repository;

import jakarta.persistence.LockModeType;
import lumato.desarrolo.tiendavirtual.dto.ProductoStatDTO;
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
            "AND (cast(:inicio as date) IS NULL OR p.fechaPedido >= :inicio) " +
            "AND (cast(:fin as date) IS NULL OR p.fechaPedido <= :fin) " +
            "ORDER BY p.fechaPedido DESC")
    Page<Pedido> buscarPedidosConFiltrosMultiTenant(
            @Param("estado") EstadoPedido estado,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            @Param("negocioId") Long negocioId,
            Pageable pageable
    );


    @Query("SELECT COALESCE(SUM(p.total), 0) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.fechaPedido >= :inicio AND p.fechaPedido <= :fin AND p.estado != 'CANCELADO'")
    Double sumIngresosEntreFechas(
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            @Param("negocioId") Long negocioId
    );

    @Query("SELECT COALESCE(SUM(COALESCE(p.costoEnvio, 0)), 0) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.fechaPedido >= :inicio AND p.fechaPedido <= :fin AND p.estado != 'CANCELADO'")
    Double sumCostoEnvioEntreFechas(
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            @Param("negocioId") Long negocioId
    );

    @Query("SELECT COALESCE(SUM(COALESCE(p.costoServicio, 0)), 0) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.fechaPedido >= :inicio AND p.fechaPedido <= :fin AND p.estado != 'CANCELADO'")
    Double sumCostoServicioEntreFechas(
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            @Param("negocioId") Long negocioId
    );

    @Query("SELECT COALESCE(SUM(COALESCE(p.costoEnvio, 0)), 0) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.estado != 'CANCELADO'")
    Double sumCostoEnvioHistorico(@Param("negocioId") Long negocioId);

    @Query("SELECT COALESCE(SUM(COALESCE(p.costoServicio, 0)), 0) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.estado != 'CANCELADO'")
    Double sumCostoServicioHistorico(@Param("negocioId") Long negocioId);

    // Cantidad de ventas acotada al negocio
    @Query("SELECT COUNT(p) FROM Pedido p WHERE p.negocio.id = :negocioId AND p.fechaPedido >= :inicio AND p.fechaPedido <= :fin AND p.estado != 'CANCELADO'")
    Long countPedidosEntreFechas(
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            @Param("negocioId") Long negocioId
    );


    @Query("SELECT p.fechaPedido, p.total FROM Pedido p WHERE p.negocio.id = :negocioId AND p.fechaPedido >= :inicio AND p.fechaPedido <= :fin AND p.estado != 'CANCELADO'")
    List<Object[]> findVentasParaGrafico(
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            @Param("negocioId") Long negocioId
    );

    @Query("SELECT new lumato.desarrolo.tiendavirtual.dto.ProductoStatDTO(" +
            "d.producto.nombre, " +
            "SUM(CAST(d.cantidad AS long)), " +
            "SUM(d.cantidad * d.precioUnitario), " +
            "MAX(d.pedido.fechaPedido)) " +
            "FROM DetallePedido d " +
            "WHERE d.pedido.negocio.id = :negocioId AND d.producto.id = :productoId AND d.pedido.estado = lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PAGADO " +
            "GROUP BY d.producto.id, d.producto.nombre")
    Optional<ProductoStatDTO> obtenerEstadisticasHistoricasPorProducto(
            @Param("productoId") Long productoId,
            @Param("negocioId") Long negocioId
    );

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