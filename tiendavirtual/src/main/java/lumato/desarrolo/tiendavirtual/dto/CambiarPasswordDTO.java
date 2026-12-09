package lumato.desarrolo.tiendavirtual.dto;


import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CambiarPasswordDTO {

    @NotBlank(message = "La contraseña actual es obligatoria")
    private String passwordActual;

    @NotBlank(message = "La nueva contraseña es obligatoria")
    @jakarta.validation.constraints.Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
    private String passwordNueva;
}
