package lumato.desarrolo.tiendavirtual.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RequestLogin {
    @NotBlank(message = "El email es obligatorio")
    @Size(max = 120)
    private String email;

    // Sin mínimo: las cuentas existentes con contraseñas cortas tienen que poder entrar
    @NotBlank(message = "La contraseña es obligatoria")
    @Size(max = 200)
    private String password;

}
