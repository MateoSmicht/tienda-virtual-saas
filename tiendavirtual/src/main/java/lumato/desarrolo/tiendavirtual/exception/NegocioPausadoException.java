package lumato.desarrolo.tiendavirtual.exception;

public class NegocioPausadoException extends RuntimeException {

    /** Clave que reconoce el frontend para mostrar el aviso en el login. */
    public static final String CLAVE = "SERVICIO_PAUSADO";
    public static final String MENSAJE = "El servicio de este negocio está pausado. Tus datos siguen guardados: escribinos para reactivarlo.";

    public NegocioPausadoException() {
        super(MENSAJE);
    }
}
