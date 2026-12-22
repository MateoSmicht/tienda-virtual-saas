package lumato.desarrolo.tiendavirtual.repository;

import jakarta.validation.constraints.NotBlank;
import lumato.desarrolo.tiendavirtual.model.Producto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductoRepository extends JpaRepository<Producto, Long> {

    Page<Producto> findAllByNegocioId(Long negocioId, Pageable pageable);

    Page<Producto> findByDisponibleTrueAndNegocioId(Long negocioId, Pageable pageable);


    Page<Producto> findByEsOfertaTrueAndDisponibleTrueAndNegocioId(Long negocioId, Pageable pageable);
    Optional<Producto> findByIdAndNegocioId(Long id, Long negocioId);

    Optional<Producto> findByCodigoBarraAndNegocioId(
            @NotBlank(message = "El código de barras es obligatorio") String codigoBarra,
            Long negocioId
    );

    // Descuenta en la propia base, así dos ventas simultáneas no se pisan. Devuelve 0 si no controla stock.
    @Modifying
    @Query("UPDATE Producto p SET p.stock = COALESCE(p.stock, 0) - :cantidad WHERE p.id = :id AND p.controlarStock = true")
    int descontarStockVendido(@Param("id") Long id, @Param("cantidad") Integer cantidad);

    @Query("SELECT p.stock FROM Producto p WHERE p.id = :id")
    Integer obtenerStock(@Param("id") Long id);

    // ==========================================
    // CONTEOS Y ESTADÍSTICAS MULTI-TENANT
    // ==========================================

    long countByNegocioId(Long negocioId);

    long countByPrecioOfertaGreaterThanAndNegocioId(Double precio, Long negocioId);

    long countByDisponibleTrueAndNegocioId(Long negocioId);

    // Sin stock cargado (null) cuenta como agotado
    @Query("SELECT COUNT(p) FROM Producto p WHERE COALESCE(p.stock, 0) <= 0 AND p.negocio.id = :negocioId")
    long contarSinStock(@Param("negocioId") Long negocioId);

    @Query("SELECT COALESCE(SUM(p.stock * p.ppp), 0) FROM Producto p WHERE p.stock > 0 AND p.negocio.id = :negocioId")
    Double calcularValorTotalInventarioPorNegocio(@Param("negocioId") Long negocioId);

    // ==========================================
    // CONSULTAS COMPLEJAS (CUSTOM QUERIES)
    // ==========================================

    @Query("SELECT p FROM Producto p WHERE p.subcategoria.categoria.id = :categoriaId AND p.negocio.id = :negocioId")
    List<Producto> buscarPorCategoriaMadreAndNegocioId(
            @Param("categoriaId") Long categoriaId,
            @Param("negocioId") Long negocioId
    );

    @Query("SELECT p FROM Producto p LEFT JOIN p.subcategoria s " +
            "WHERE p.negocio.id = :negocioId " +
            "AND (:busqueda IS NULL OR LOWER(p.nombre) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR LOWER(p.codigoBarra) LIKE LOWER(CONCAT('%', :busqueda, '%'))) " +
            "AND (:categoriaId IS NULL OR s.categoria.id = :categoriaId) " +
            "AND (:subcategoriaId IS NULL OR p.subcategoria.id = :subcategoriaId) " +
            "AND (:stockMax IS NULL OR COALESCE(p.stock, 0) <= :stockMax) " +
            "AND (:todos = true OR p.disponible = true)")
    Page<Producto> buscarConFiltrosDinamicosMultiTenant(
            @Param("busqueda") String busqueda,
            @Param("categoriaId") Long categoriaId,
            @Param("subcategoriaId") Long subcategoriaId,
            @Param("stockMax") Integer stockMax,
            @Param("todos") boolean todos,
            @Param("negocioId") Long negocioId,
            Pageable pageable
    );

    // Productos asociados a un proveedor (para el aumento masivo y su vista previa)
    List<Producto> findByProveedorIdAndNegocioIdOrderByNombreAsc(Long proveedorId, Long negocioId);

    @Query("SELECT p.proveedor.id, COUNT(p) FROM Producto p WHERE p.negocio.id = :negocioId AND p.proveedor IS NOT NULL GROUP BY p.proveedor.id")
    List<Object[]> contarProductosPorProveedor(@Param("negocioId") Long negocioId);

    @Modifying
    @Transactional
    @Query("UPDATE Producto p SET p.proveedor = null WHERE p.proveedor.id = :proveedorId AND p.negocio.id = :negocioId")
    int desasociarProveedor(@Param("proveedorId") Long proveedorId, @Param("negocioId") Long negocioId);

    @Modifying
    @Transactional
    @Query("UPDATE Producto p SET p.esOferta = false, p.precioOferta = null, p.fechaFinOferta = null WHERE p.negocio.id = :negocioId AND p.esOferta = true")
    int quitarTodasLasOfertasPorNegocio(@Param("negocioId") Long negocioId);

    @Modifying
    @Transactional
    @Query("UPDATE Producto p SET p.esOferta = false, p.precioOferta = null, p.fechaFinOferta = null WHERE p.negocio.id = :negocioId AND p.id IN :ids")
    int quitarOfertasPorIdsYNegocio(@Param("ids") List<Long> ids, @Param("negocioId") Long negocioId);

    List<Producto> findByEsOfertaTrueAndFechaFinOfertaBefore(LocalDateTime ahora);

    Optional<Producto> findFirstByCodigoBarra(String codigoBarras);
    Page<Producto> findByNegocioIdAndDisponibleTrueAndEsOfertaTrue(Long negocioId, Pageable pageable);
    Page<Producto> findByNegocioIdAndDisponibleTrue(Long negocioId,Pageable pageable);

    @Query("SELECT p FROM Producto p WHERE p.negocio.id = :negocioId AND p.disponible = true " +
            "AND (:categoriaId IS NULL OR p.subcategoria.categoria.id = :categoriaId) " +
            "AND (:subcategoriaId IS NULL OR p.subcategoria.id = :subcategoriaId) " +
            "AND (:busqueda IS NULL OR LOWER(p.nombre) LIKE LOWER(CONCAT('%', :busqueda, '%')))")
    Page<Producto> findCatalogoPublicoFiltrado(
            @Param("negocioId") Long negocioId,
            @Param("categoriaId") Long categoriaId,
            @Param("subcategoriaId") Long subcategoriaId,
            @Param("busqueda") String busqueda,
            Pageable pageable
    );
}
