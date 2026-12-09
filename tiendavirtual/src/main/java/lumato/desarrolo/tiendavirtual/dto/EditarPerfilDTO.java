package lumato.desarrolo.tiendavirtual.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class EditarPerfilDTO {
    @Size(max = 60, message = "El nombre no puede superar 60 caracteres")
    private String nombre;

    @Size(max = 60, message = "El apellido no puede superar 60 caracteres")
    private String apellido;

    @Email(message = "El formato del email no es válido")
    @Size(max = 120, message = "El email no puede superar 120 caracteres")
    private String email;

    @Size(max = 30, message = "El teléfono no puede superar 30 caracteres")
    @Pattern(regexp = "^[0-9+() -]*$", message = "El teléfono solo puede contener números, espacios y + - ( )")
    private String telefono;
}
