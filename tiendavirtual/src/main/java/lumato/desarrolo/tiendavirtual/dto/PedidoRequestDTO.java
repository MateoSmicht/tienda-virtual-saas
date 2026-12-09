package lumato.desarrolo.tiendavirtual.dto;


import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lumato.desarrolo.tiendavirtual.model.enums.MetodoPago;

import java.util.List;

@Data
public class PedidoRequestDTO {
    private Long usuarioId;
    private Long cajeroId;

    @Size(max = 500, message = "El mensaje no puede superar 500 caracteres")
    private String mensaje;

    private MetodoPago metodoPago;

    @NotEmpty(message = "El pedido debe tener al menos un producto")
    @Size(max = 200, message = "El pedido no puede tener más de 200 productos distintos")
    private List<@Valid ItemCarritoDTO> items;
}
