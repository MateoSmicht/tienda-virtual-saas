package lumato.desarrolo.tiendavirtual.repository;

import lumato.desarrolo.tiendavirtual.dto.ResumenBoletaDTO;
import lumato.desarrolo.tiendavirtual.model.MovimientoStock;
import lumato.desarrolo.tiendavirtual.model.enums.TipoMovimientoStock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface MovimientoStockRepository extends JpaRepository<MovimientoStock, Long> {


    // Auditoría general del comercio
    Page<MovimientoStock> findByNegocioIdOrderByFechaDesc(Long negocioId, Pageable pageable);
    Page<MovimientoStock> findByProductoIdAndNegocioIdOrderByFechaDesc(Long productoId, Long negocioId, Pageable pageable);

    // Consulta dinámica a prueba de nulos para los filtros
    @Query("SELECT m FROM MovimientoStock m WHERE m.negocio.id = :negocioId " +
            "AND (:tipo IS NULL OR m.tipo = :tipo) " +
            "AND (cast(:inicio as date) IS NULL OR m.fecha >= :inicio) " +
            "AND (cast(:fin as date) IS NULL OR m.fecha <= :fin) " +
            "ORDER BY m.fecha DESC")
    Page<MovimientoStock> buscarHistorialConFiltros(
            @Param("negocioId") Long negocioId,
            @Param("tipo") TipoMovimientoStock tipo,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            Pageable pageable
    );

    // Búsqueda de todos los ítems de una boleta por su fecha exacta
    List<MovimientoStock> findByNegocioIdAndFecha(Long negocioId, LocalDateTime fecha);

    @Query("SELECT new lumato.desarrolo.tiendavirtual.dto.ResumenBoletaDTO(" +
            "MIN(m.id), m.fecha, m.tipo, u.nombre, p.nombre, COUNT(m.id), SUM(m.cantidad)) " +
            "FROM MovimientoStock m " +
            "LEFT JOIN m.usuario u " +
            "LEFT JOIN m.proveedor p " +
            "WHERE m.negocio.id = :negocioId " +
            "AND (:tipo IS NULL OR m.tipo = :tipo) " +
            "AND (cast(:inicio as date) IS NULL OR m.fecha >= :inicio) " +
            "AND (cast(:fin as date) IS NULL OR m.fecha <= :fin) " +
            "GROUP BY m.fecha, m.tipo, u.nombre, p.nombre " +
            "ORDER BY m.fecha DESC")
    Page<ResumenBoletaDTO> buscarBoletasAgrupadas(
            @Param("negocioId") Long negocioId,
            @Param("tipo") TipoMovimientoStock tipo,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin,
            Pageable pageable
    );

    // Para completar el proveedor de los productos con las boletas ya cargadas (más nuevas primero)
    @Query("SELECT m FROM MovimientoStock m JOIN FETCH m.producto p JOIN FETCH m.proveedor " +
           "WHERE m.proveedor IS NOT NULL AND p.proveedor IS NULL ORDER BY m.fecha DESC, m.id DESC")
    List<MovimientoStock> comprasConProveedorDeProductosSinProveedor();

    // Con stock y costo, y cuyo último movimiento (venta o ingreso) fue antes de la fecha.
    // [productoId, nombre, stock, costo, último movimiento]
    @Query("SELECT p.id, p.nombre, p.stock, p.ppp, MAX(m.fecha) FROM MovimientoStock m JOIN m.producto p " +
            "WHERE p.negocio.id = :negocioId AND p.controlarStock = true AND p.stock > 0 AND p.ppp > 0 " +
            "GROUP BY p.id, p.nombre, p.stock, p.ppp HAVING MAX(m.fecha) < :desde")
    List<Object[]> productosSinMovimientoDesde(@Param("desde") LocalDateTime desde, @Param("negocioId") Long negocioId);
}
