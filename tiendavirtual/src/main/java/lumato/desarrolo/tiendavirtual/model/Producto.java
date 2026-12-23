package lumato.desarrolo.tiendavirtual.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.antlr.v4.runtime.misc.NotNull;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Data
@Table(name = "productos", indexes = {
        @Index(name = "idx_codigo_negocio", columnList = "codigo_barra, negocio_id")
}, uniqueConstraints = {
        // El mismo código puede estar en varias tiendas, pero una sola vez en cada una
        @UniqueConstraint(name = "uk_producto_codigo_negocio", columnNames = {"codigo_barra", "negocio_id"})
})

public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "El código de barras es obligatorio")
    private String codigoBarra;

    @NotBlank(message = "El nombre no puede estar vacío")
    private String nombre;
    @Column(columnDefinition = "TEXT")
    private String descripcion;
    private String imagenUrl;
    @NotNull
    @DecimalMin(value = "0.1", message = "El precio debe ser mayor a 0")
    private Double precio;


    private Boolean controlarStock = false;
    private Integer stock;
    private Double ppp;
    private Boolean disponible = true;
    private Boolean esOferta = false;
    private Double precioOferta;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss'Z'")
    private LocalDateTime fechaFinOferta;

    @ManyToOne
    @JoinColumn(name = "subcategoria_id", nullable = false)
    private Subcategoria subcategoria;
    @ManyToOne
    @JoinColumn(name = "proveedor_id")
    private Proveedor proveedor;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    /** Lo que se cobra hoy: el precio de oferta si está vigente (su vencimiento se guarda en UTC). */
    public Double precioVigente() {
        boolean ofertaVigente = Boolean.TRUE.equals(esOferta) && precioOferta != null
                && (fechaFinOferta == null || fechaFinOferta.isAfter(LocalDateTime.now(ZoneOffset.UTC)));
        return ofertaVigente ? precioOferta : precio;
    }

}
