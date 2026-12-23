package lumato.desarrolo.tiendavirtual.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.MetodoPago;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "pedidos")
@Data
@NoArgsConstructor
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime fechaPedido;
    private Double total;
    private Double costoEnvio = 0.0;
    private Double costoServicio = 0.0;

    @Enumerated(EnumType.STRING)
    private MetodoPago metodoPago; // EFECTIVO, TRANSFERENCIA, MERCADO_PAGO

    @Enumerated(EnumType.STRING)
    private EstadoPedido estado; // PENDIENTE, PAGADO, ENTREGADO, CANCELADO
    @ManyToOne
    @JoinColumn(name = "usuario_id", nullable = true)
    private Usuario usuario;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetallePedido> detalles = new ArrayList<>();

    private Long cajaId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @Column(columnDefinition = "TEXT")
    private String mensaje;

    // --- Mercado Pago ---

    // Número de operación: con este dato se busca el cobro en Mercado Pago ante un reclamo
    private Long mpPaymentId;

    // Identifica al pedido dentro de Mercado Pago
    @JsonIgnore
    @Column(length = 64, unique = true)
    private String mpReferencia;

    @JsonIgnore
    @Column(length = 500)
    private String mpLink;

    @JsonIgnore
    private LocalDateTime mpLinkVence;

    // Problemas con el cobro que el local tiene que resolver (monto distinto, devolución, falta de stock)
    @Column(columnDefinition = "TEXT")
    private String alertaPago;

    // --- Preparación (solo pedidos online) ---

    private LocalDateTime preparadoEn;

    // Lo que no se consiguió, para avisarle al cliente
    @Column(columnDefinition = "TEXT")
    private String faltantes;

    // Cuánto pagó el cliente por esos faltantes
    private Double montoFaltante;

    // Diferencia por productos cambiados o agregados después de pagar: positiva si hay que cobrarla,
    // negativa si hay que devolverla
    private Double ajusteCobro;

    public void volverAPreparar() {
        this.preparadoEn = null;
        this.faltantes = null;
        this.montoFaltante = null;
    }

    /** Link para pagar, o null si el pedido ya no se puede pagar. */
    public String linkDePagoVigente() {
        boolean sePuedePagar = estado == EstadoPedido.PENDIENTE && mpPaymentId == null
                && mpLinkVence != null && mpLinkVence.isAfter(LocalDateTime.now());
        return sePuedePagar ? mpLink : null;
    }

    // Antes de guardar por primera vez en MySQL, seteamos la fecha y el estado
    // inicial
    @PrePersist
    public void prePersist() {
        this.fechaPedido = LocalDateTime.now();
        if (this.estado == null) {
            this.estado = EstadoPedido.PENDIENTE;
        }
    }

    public void addDetalle(DetallePedido detalle) {
        detalles.add(detalle);
        detalle.setPedido(this);
    }

}