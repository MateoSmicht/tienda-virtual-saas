package lumato.desarrolo.tiendavirtual.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

@Entity
@Table(name = "negocios")
@Data
@NoArgsConstructor
public class Negocio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre; // Ej: "Ferretería San Martín"

    @Column(unique = true)
    private String slug; // Para la URL personalizada, ej: "ferreteria-san-martin"

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean ecommerceHabilitado = false;

    private String cuit;

    private String direccion;

    private String telefono;

    private String logoUrl;

    private String emailContacto;
    private Boolean activo = true; // Para poder suspender el servicio si no pagan la suscripción

    private LocalDateTime fechaRegistro = LocalDateTime.now();

    // Secreto de la cuenta de Mercado Pago del local: nunca sale en el JSON de la API ni en logs.
    @JsonIgnore
    @ToString.Exclude
    private String mpAccessToken;
    // --- Configuración de Pagos ---

    @Column(length = 22)
    private String cbu;

    private String alias;

    private Double costoEnvio;

    private Double costoServicio;

    private String telefonoWhatsapp; // Para que el cliente envíe el comprobante directo

    // ID de medición de Google Analytics 4 del propio local (ej: "G-ABC123XYZ"). Opcional:
    // si está cargado, las visitas de su tienda también se envían a su cuenta de Analytics.
    @Column(length = 20)
    private String googleAnalyticsId;

    /** Solo se pausa con activo = false: si está vacío, el negocio sigue funcionando. */
    public boolean estaPausado() {
        return Boolean.FALSE.equals(activo);
    }

    public boolean tiendaOnlineActiva() {
        return Boolean.TRUE.equals(ecommerceHabilitado) && !estaPausado();
    }


}