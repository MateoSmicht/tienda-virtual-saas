package lumato.desarrolo.tiendavirtual.exception;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // Errores de @Valid en los DTO (formularios): 400 con un mensaje legible.
    // Devuelve "mensaje" y también "error", que es la clave que leen algunas pantallas del frontend.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> manejarFormularioInvalido(MethodArgumentNotValidException ex) {
        String mensajes = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining(". "));
        if (mensajes.isBlank()) {
            mensajes = "Datos inválidos";
        }
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("mensaje", mensajes);
        cuerpo.put("error", mensajes);
        cuerpo.put("codigo", 400);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(cuerpo);
    }

    // JSON mal formado o valores imposibles (ej: un rol inexistente): 400 en vez de 500
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorDetalle> manejarJsonInvalido(org.springframework.http.converter.HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorDetalle("Datos inválidos en la solicitud", 400));
    }

    // Si es un código duplicado, mandamos 409 (Conflict)
    @ExceptionHandler(CodigoBarraDuplicadoException.class)
    public ResponseEntity<ErrorDetalle> manejarDuplicados(CodigoBarraDuplicadoException ex) {
        ErrorDetalle error = new ErrorDetalle(ex.getMessage(), 409);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    // Si un producto no existe, mandamos 404 (Not Found)
    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ErrorDetalle> manejarNoEncontrado(EntityNotFoundException ex) {
        ErrorDetalle error = new ErrorDetalle(ex.getMessage(), 404);
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }

    // Este queda como "red de seguridad" para cualquier otro error inesperado
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorDetalle> manejarCualquierError(Exception ex) {
        System.err.println("=== ERROR ATRAPADO POR EL MANEJADOR GLOBAL ===");
        ex.printStackTrace();

        ErrorDetalle error = new ErrorDetalle("Ocurrió un error inesperado", 500);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    @ExceptionHandler(StockInsuficienteException.class)
    public ResponseEntity<ErrorDetalle> manejarStockInsuficiente(StockInsuficienteException ex) {
        // 422 Unprocessable Entity es el código ideal para "el formato está bien pero la lógica de negocio falla"
        ErrorDetalle error = new ErrorDetalle(ex.getMessage(), 422);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(error);
    }

    @ExceptionHandler(ProductoNoEncontradoException.class)
    public ResponseEntity<ErrorDetalle> manejarNoEncontrado(ProductoNoEncontradoException ex) {
        // 404 Not Found
        ErrorDetalle error = new ErrorDetalle(ex.getMessage(), 404);
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }

    @ExceptionHandler(EmailDuplicadoException.class)
    public ResponseEntity<ErrorDetalle> manejarEmailDuplicado(EmailDuplicadoException ex) {
        // 409 Conflict es el código HTTP correcto para "Ya existe"
        ErrorDetalle error = new ErrorDetalle(ex.getMessage(), 409);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    @ExceptionHandler(CategoriaDuplicadaException.class)
    public ResponseEntity<ErrorDetalle> categoriaDuplicadaException(CategoriaDuplicadaException ex) {
        // 409 Conflict es el código HTTP correcto para "Ya existe"
        ErrorDetalle error = new ErrorDetalle(ex.getMessage(), 409);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    // Login: email o contraseña incorrectos, avisando cuántos intentos quedan antes del bloqueo
    @ExceptionHandler(CredencialesInvalidasException.class)
    public ResponseEntity<Map<String, Object>> manejarCredencialesInvalidas(CredencialesInvalidasException ex) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("mensaje", ex.getMessage());
        cuerpo.put("codigo", 401);
        cuerpo.put("intentosRestantes", ex.getIntentosRestantes());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(cuerpo);
    }

    // Negocio suspendido: la contraseña es correcta pero no puede entrar
    @ExceptionHandler(NegocioPausadoException.class)
    public ResponseEntity<Map<String, Object>> manejarNegocioPausado(NegocioPausadoException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "error", NegocioPausadoException.CLAVE, "mensaje", ex.getMessage(), "codigo", 403));
    }

    // Login: cuenta bloqueada temporalmente por demasiados intentos fallidos
    @ExceptionHandler(LoginBloqueadoException.class)
    public ResponseEntity<Map<String, Object>> manejarLoginBloqueado(LoginBloqueadoException ex) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("mensaje", ex.getMessage());
        cuerpo.put("codigo", 429);
        cuerpo.put("segundosRestantes", ex.getSegundosRestantes());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", String.valueOf(ex.getSegundosRestantes()))
                .body(cuerpo);
    }

    //errores de Login (Contraseña incorrecta)
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorDetalle> handleBadCredentialsException(BadCredentialsException ex, HttpServletRequest request) {
        ErrorDetalle error = new ErrorDetalle(ex.getMessage(), 401); // OJO: Lo cambié a 401 que es el correcto para "No Autorizado"
        return new ResponseEntity<>(error, HttpStatus.UNAUTHORIZED);
    }


    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorDetalle> manejarValidacionesDeHibernate(ConstraintViolationException ex) {
        // Esto agarra todos los errores (ej: "email no puede estar vacío", "password es muy largo") y los junta
        String mensajesDeError = ex.getConstraintViolations().stream()
                .map(violacion -> violacion.getPropertyPath() + ": " + violacion.getMessage())
                .collect(Collectors.joining(", "));

        ErrorDetalle error = new ErrorDetalle("Error de validación: " + mensajesDeError, 400);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }
}