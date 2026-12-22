package lumato.desarrolo.tiendavirtual.dto;


import lombok.Data;
@Data
public class IngresoUnidadStockDTO {
    private Integer cantidad;
    private Double precioCompra; // Lo que te costó en el mayorista
    private Double precio; // Precio de venta. Opcional: si no viene, queda el que tenía
}
