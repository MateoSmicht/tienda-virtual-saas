package lumato.desarrolo.tiendavirtual.exception;

import org.springframework.security.authentication.BadCredentialsException;

/** Email o contraseña incorrectos, con los intentos que quedan antes del bloqueo (HTTP 401). */
public class CredencialesInvalidasException extends BadCredentialsException {

    private final int intentosRestantes;

    public CredencialesInvalidasException(int intentosRestantes) {
        super("Email o contraseña incorrectos");
        this.intentosRestantes = intentosRestantes;
    }

    public int getIntentosRestantes() {
        return intentosRestantes;
    }
}
