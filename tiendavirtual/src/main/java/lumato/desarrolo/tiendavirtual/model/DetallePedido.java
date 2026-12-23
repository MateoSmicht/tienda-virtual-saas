package lumato.desarrolo.tiendavirtual.model;


import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "detalle_pedidos")
@Data
public class DetallePedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Integer cantidad;

    private Double precioUnitario;

    // Lo que le costaba al local cuando lo vendió: así la ganancia no cambia si después aumenta el proveedor.
    // Vacío si el producto no tenía costo cargado. Es un dato interno: no sale en la API
    @JsonIgnore
    private Double costoUnitario;

    // --- Preparación del pedido ---

    @JsonIgnore
    private Integer cantidadPreparada;

    // No está en el local: lo que falta va a la lista del mayorista
    @JsonIgnore
    private Boolean enMayorista;

    // Relación con el producto físico
    @ManyToOne
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    // Relación con la cabecera del pedido
    @ManyToOne
    @JoinColumn(name = "pedido_id", nullable = false)
    @JsonIgnore // Esto evita bucles infinitos cuando Spring convierte los datos a JSON
    private Pedido pedido;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id", nullable = false)

    private Negocio negocio;

    public DetallePedido() {}

    // Se sumó mientras se preparaba (no lo pidió el cliente al comprar)
    @JsonIgnore
    private Boolean agregado;

    // Si entró en lugar de otro producto: cuál era y a qué precio, para poder deshacerlo
    @JsonIgnore
    private Long reemplazaAId;
    @JsonIgnore
    private String reemplazaANombre;
    @JsonIgnore
    private Double reemplazaAPrecio;

    public int unidadesPreparadas() {
        return cantidadPreparada == null ? 0 : Math.min(cantidadPreparada, cantidad); // la cantidad pudo bajar después
    }

    public int unidadesQueFaltan() {
        return cantidad - unidadesPreparadas();
    }

    /** Suma unidades compradas para este pedido. El costo queda promediado con el de las que ya estaban. */
    public void sumarComprado(int unidades, double costo) {
        int habia = unidadesPreparadas();
        double costoAnterior = costoUnitario != null ? costoUnitario : costo;
        this.costoUnitario = Math.round((habia * costoAnterior + unidades * costo) / (habia + unidades) * 100) / 100.0;
        this.cantidadPreparada = habia + unidades;
    }

    /** Toma el costo que el producto tiene en este momento. */
    public void guardarCosto() {
        Double costo = producto.getPpp();
        this.costoUnitario = costo != null && costo > 0 ? costo : null;
    }

}