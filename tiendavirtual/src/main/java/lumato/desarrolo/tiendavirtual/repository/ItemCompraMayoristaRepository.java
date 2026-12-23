package lumato.desarrolo.tiendavirtual.repository;

import jakarta.persistence.LockModeType;
import lumato.desarrolo.tiendavirtual.model.ItemCompraMayorista;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ItemCompraMayoristaRepository extends JpaRepository<ItemCompraMayorista, Long> {

    @Query("SELECT i FROM ItemCompraMayorista i JOIN FETCH i.producto WHERE i.negocio.id = :negocioId")
    List<ItemCompraMayorista> buscarCompra(@Param("negocioId") Long negocioId);

    // Con bloqueo: si se toca dos veces "Terminar", la segunda espera y encuentra la compra ya vacía
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM ItemCompraMayorista i WHERE i.negocio.id = :negocioId ORDER BY i.producto.id")
    List<ItemCompraMayorista> buscarCompraConBloqueo(@Param("negocioId") Long negocioId);

    Optional<ItemCompraMayorista> findByNegocioIdAndProductoId(Long negocioId, Long productoId);
}
