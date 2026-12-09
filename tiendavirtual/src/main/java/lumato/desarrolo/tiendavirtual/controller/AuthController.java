package lumato.desarrolo.tiendavirtual.controller;

import jakarta.validation.Valid;
import lumato.desarrolo.tiendavirtual.dto.AuthResponseDTO;
import lumato.desarrolo.tiendavirtual.dto.RecuperarPasswordDTO;
import lumato.desarrolo.tiendavirtual.dto.RequestLogin;
import lumato.desarrolo.tiendavirtual.dto.ResetPasswordDTO;
import lumato.desarrolo.tiendavirtual.model.Usuario;
import lumato.desarrolo.tiendavirtual.service.AuthService;
import lumato.desarrolo.tiendavirtual.utils.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService service;

    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody RequestLogin request) {
        // Si la contraseña está mal, el servicio lanza la excepción.
        Usuario user = service.login(request.getEmail(), request.getPassword());

        // Generamos el token
        String token = JwtUtil.generateToken(user);

        Long negocioId = user.getNegocio().getId();
        String nombreNegocio = user.getNegocio().getNombre();

        return ResponseEntity.ok(new AuthResponseDTO(token, user.getId(), user.getEmail(), negocioId, nombreNegocio));
    }

    @PostMapping("/recuperar-password")
    public ResponseEntity<?> solicitarRecuperacion(@Valid @RequestBody RecuperarPasswordDTO dto) {
        try {
            service.solicitarRecuperacionPassword(dto.getEmail());
        } catch (RuntimeException e) {
            // Se registra en el servidor, pero el cliente recibe SIEMPRE la misma respuesta
            System.err.println("Error en recuperación de password: " + e.getMessage());
        }
        // Misma respuesta exista o no el email, para evitar ataques de enumeración
        return ResponseEntity.ok(Map.of("mensaje", "Si el correo existe, se envió un enlace."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> confirmarNuevaPassword(@Valid @RequestBody ResetPasswordDTO dto) {
        try {
            service.resetearPassword(dto.getToken(), dto.getNuevaPassword());
            return ResponseEntity.ok(Map.of("mensaje", "Contraseña cambiada con éxito."));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
