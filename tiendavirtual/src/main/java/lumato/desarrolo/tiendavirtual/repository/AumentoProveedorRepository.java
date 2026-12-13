package lumato.desarrolo.tiendavirtual.repository;

import lumato.desarrolo.tiendavirtual.model.AumentoProveedor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AumentoProveedorRepository extends JpaRepository<AumentoProveedor, Long> {

    List<AumentoProveedor> findByProveedorIdAndNegocioIdOrderByFechaDesc(Long proveedorId, Long negocioId);

    List<AumentoProveedor> findByNegocioIdOrderByFechaDesc(Long negocioId);

    @Modifying
    @Query("DELETE FROM AumentoProveedor a WHERE a.proveedor.id = :proveedorId AND a.negocio.id = :negocioId")
    void borrarPorProveedor(@Param("proveedorId") Long proveedorId, @Param("negocioId") Long negocioId);
}
