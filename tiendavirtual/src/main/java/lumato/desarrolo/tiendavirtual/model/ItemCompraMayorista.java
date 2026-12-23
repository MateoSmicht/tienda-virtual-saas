package lumato.desarrolo.tiendavirtual.model;

import jakarta.persistence.*;
import lombok.Data;

/** Lo que se va cargando durante una compra en el mayorista. Se vacía al terminarla. */
@Entity
@Data
@Table(name = "compra_mayorista", uniqueConstraints =
        @UniqueConstraint(name = "uk_compra_negocio_producto", columnNames = {"negocio_id", "producto_id"}))
public class ItemCompraMayorista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @Column(nullable = false)
    private Integer cantidad = 0;

    // Lo que se paga por unidad. Vacío hasta que se carga
    private Double costo;
}
