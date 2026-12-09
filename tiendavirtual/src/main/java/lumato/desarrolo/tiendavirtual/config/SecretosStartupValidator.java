package lumato.desarrolo.tiendavirtual.config;

import jakarta.annotation.PostConstruct;
import lumato.desarrolo.tiendavirtual.utils.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Impide que el backend arranque sin una clave JWT propia.
 * Sin JWT_SECRET, cualquiera que conozca el código podría fabricar tokens de ADMIN.
 *
 * En tests se desactiva con app.security.jwt-secret-requerido=false
 * (src/test/resources/application.properties).
 */
@Component
public class SecretosStartupValidator {

    @Value("${app.security.jwt-secret-requerido:true}")
    private boolean jwtSecretRequerido;

    @PostConstruct
    public void validar() {
        if (!jwtSecretRequerido) {
            return;
        }
        if (!JwtUtil.secretoConfigurado()) {
            throw new IllegalStateException(
                    "Falta la variable de entorno JWT_SECRET (mínimo " + JwtUtil.LARGO_MINIMO_SECRETO
                            + " caracteres). Generala con: openssl rand -base64 48");
        }
    }
}
