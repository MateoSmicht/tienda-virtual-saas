package lumato.desarrolo.tiendavirtual.dto;


import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lumato.desarrolo.tiendavirtual.model.enums.Rol;

@Data
public class RegistroRequestDTO {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 60, message = "El nombre no puede superar 60 caracteres")
    private String nombre;

    @NotBlank(message = "El apellido es obligatorio")
    @Size(max = 60, message = "El apellido no puede superar 60 caracteres")
    private String apellido;

    @NotBlank(message = "El email es obligatorio")
    @Email(message = "El formato del email no es válido")
    @Size(max = 120, message = "El email no puede superar 120 caracteres")
    private String email;

    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
    private String password;

    @Size(max = 30, message = "El teléfono no puede superar 30 caracteres")
    @Pattern(regexp = "^[0-9+() -]*$", message = "El teléfono solo puede contener números, espacios y + - ( )")
    private String telefono;

    @Size(max = 60)
    private String tiendaSlug;

    private Rol rol;
}
