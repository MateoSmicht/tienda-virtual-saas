package lumato.desarrolo.tiendavirtual.service;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limita los intentos fallidos de login POR CUENTA (email).
 *
 * Tras MAX_INTENTOS contraseñas incorrectas seguidas, la cuenta queda bloqueada
 * DURACION_BLOQUEO. Complementa el límite por IP de Nginx: este frena a quien prueba
 * contraseñas contra una misma cuenta aunque vaya cambiando de IP.
 *
 * Se cuenta también para emails que no existen, así la respuesta no revela qué cuentas existen.
 * Vive en memoria (un solo backend): reiniciar el backend limpia los contadores.
 */
@Service
public class  LoginIntentosService {

    public static final int MAX_INTENTOS = 5;
    public static final Duration DURACION_BLOQUEO = Duration.ofMinutes(15);
    // Los fallos más viejos que esto no cuentan (un error por día nunca bloquea)
    private static final Duration VENTANA_INTENTOS = Duration.ofMinutes(15);
    private static final int LIMPIAR_DESDE = 10_000;

    private static final class Registro {
        int fallos;
        Instant ultimoFallo;
        Instant bloqueadoHasta;
    }

    private final Map<String, Registro> registros = new ConcurrentHashMap<>();

    /** Segundos que faltan para desbloquear la cuenta; 0 si no está bloqueada. */
    public long segundosDeBloqueo(String email) {
        Registro r = registros.get(clave(email));
        if (r == null) {
            return 0;
        }
        synchronized (r) {
            if (r.bloqueadoHasta == null) {
                return 0;
            }
            long restantes = Duration.between(Instant.now(), r.bloqueadoHasta).getSeconds();
            return Math.max(restantes, 0);
        }
    }

    /**
     * Registra un fallo y devuelve cuántos intentos quedan antes del bloqueo
     * (0 = la cuenta acaba de quedar bloqueada).
     */
    public int registrarFallo(String email) {
        limpiarSiHaceFalta();
        Instant ahora = Instant.now();
        Registro r = registros.computeIfAbsent(clave(email), k -> new Registro());
        synchronized (r) {
            // Un bloqueo vencido o fallos viejos: se arranca de cero
            boolean bloqueoVencido = r.bloqueadoHasta != null && !ahora.isBefore(r.bloqueadoHasta);
            boolean fallosViejos = r.ultimoFallo != null && r.ultimoFallo.plus(VENTANA_INTENTOS).isBefore(ahora);
            if (bloqueoVencido || fallosViejos) {
                r.fallos = 0;
                r.bloqueadoHasta = null;
            }
            r.fallos++;
            r.ultimoFallo = ahora;
            if (r.fallos >= MAX_INTENTOS) {
                r.bloqueadoHasta = ahora.plus(DURACION_BLOQUEO);
                return 0;
            }
            return MAX_INTENTOS - r.fallos;
        }
    }

    public void registrarExito(String email) {
        registros.remove(clave(email));
    }

    private String clave(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    // Evita que el mapa crezca sin límite si alguien prueba miles de emails distintos
    private void limpiarSiHaceFalta() {
        if (registros.size() < LIMPIAR_DESDE) {
            return;
        }
        Instant ahora = Instant.now();
        registros.entrySet().removeIf(e -> {
            Registro r = e.getValue();
            synchronized (r) {
                boolean bloqueado = r.bloqueadoHasta != null && ahora.isBefore(r.bloqueadoHasta);
                boolean reciente = r.ultimoFallo != null && r.ultimoFallo.plus(VENTANA_INTENTOS).isAfter(ahora);
                return !bloqueado && !reciente;
            }
        });
    }
}
