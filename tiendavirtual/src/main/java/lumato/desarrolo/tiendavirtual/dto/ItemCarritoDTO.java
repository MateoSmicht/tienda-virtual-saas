package lumato.desarrolo.tiendavirtual.dto;


import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ItemCarritoDTO {

    @NotNull(message = "Falta el producto")
    private Long productoId;

    @NotNull(message = "Falta la cantidad")
    @Min(value = 1, message = "La cantidad mínima es 1")
    @Max(value = 10000, message = "La cantidad máxima por producto es 10000")
    private Integer cantidad;

}
