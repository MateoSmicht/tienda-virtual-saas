package lumato.desarrolo.tiendavirtual.dto;

import lombok.Data;

// Pedido de aumento masivo para los productos de un proveedor
@Data
public class AumentoProveedorDTO {
    private Double porcentaje;
    private String aplicarA = "AMBOS";   // AMBOS, COSTO o PRECIO
    private Integer redondeo = 0;        // 0, 10, 50 o 100
    private Boolean ajustarOfertas = false;
}
