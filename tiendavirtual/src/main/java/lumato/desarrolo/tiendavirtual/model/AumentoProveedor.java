package lumato.desarrolo.tiendavirtual.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

// Registro de cada aumento masivo aplicado a los productos de un proveedor
@Entity
@Table(name = "aumentos_proveedor", indexes = {
        @Index(name = "idx_aumento_negocio_proveedor", columnList = "negocio_id, proveedor_id")
})
@Data
@NoArgsConstructor
public class AumentoProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss'Z'")
    private LocalDateTime fecha; // UTC

    @Column(nullable = false)
    private Double porcentaje;

    // AMBOS (costo y precio de venta), COSTO o PRECIO
    @Column(nullable = false, length = 10)
    private String aplicarA;

    private Integer redondeo; // 0 = sin redondeo; 10, 50, 100 = hacia arriba a ese múltiplo

    private Boolean ajustoOfertas;

    private Integer cantidadProductos;

    private String usuarioEmail;

    @JsonIgnore
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proveedor_id", nullable = false)
    private Proveedor proveedor;

    @JsonIgnore
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;
}
