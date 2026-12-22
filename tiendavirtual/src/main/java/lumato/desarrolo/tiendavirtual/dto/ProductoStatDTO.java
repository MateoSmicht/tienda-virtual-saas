package lumato.desarrolo.tiendavirtual.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class ProductoStatDTO {
    private String nombre;
    private Long totalVendido;
    private Double totalRecaudado;
    private Double totalGanancia; // null si el producto no tiene costo cargado
    private LocalDateTime ultimaFecha;
}
