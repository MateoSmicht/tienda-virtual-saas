package lumato.desarrolo.tiendavirtual.exception;

/** La cuenta superó el máximo de intentos fallidos y está bloqueada temporalmente (HTTP 429). */
public class LoginBloqueadoException extends RuntimeException {

    private final long segundosRestantes;

    public LoginBloqueadoException(long segundosRestantes) {
        super("Realizaste demasiados intentos fallidos. Esperá unos minutos antes de volver a intentar.");
        this.segundosRestantes = segundosRestantes;
    }

    public long getSegundosRestantes() {
        return segundosRestantes;
    }
}
