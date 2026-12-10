package lumato.desarrolo.tiendavirtual.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginIntentosServiceTest {

    private final LoginIntentosService servicio = new LoginIntentosService();

    @Test
    void descuentaIntentosYBloqueaAlLlegarAlMaximo() {
        for (int i = 1; i < LoginIntentosService.MAX_INTENTOS; i++) {
            assertEquals(LoginIntentosService.MAX_INTENTOS - i, servicio.registrarFallo("cliente@test.com"));
            assertEquals(0, servicio.segundosDeBloqueo("cliente@test.com"));
        }

        assertEquals(0, servicio.registrarFallo("cliente@test.com"));
        assertTrue(servicio.segundosDeBloqueo("cliente@test.com") > 0);
    }

    @Test
    void elEmailNoDistingueMayusculasNiEspacios() {
        for (int i = 0; i < LoginIntentosService.MAX_INTENTOS; i++) {
            servicio.registrarFallo("Cliente@Test.com ");
        }
        assertTrue(servicio.segundosDeBloqueo("cliente@test.com") > 0);
    }

    @Test
    void unLoginCorrectoReiniciaElContador() {
        servicio.registrarFallo("cliente@test.com");
        servicio.registrarFallo("cliente@test.com");
        servicio.registrarExito("cliente@test.com");

        assertEquals(LoginIntentosService.MAX_INTENTOS - 1, servicio.registrarFallo("cliente@test.com"));
    }

    @Test
    void cadaCuentaTieneSuPropioContador() {
        for (int i = 0; i < LoginIntentosService.MAX_INTENTOS; i++) {
            servicio.registrarFallo("atacado@test.com");
        }
        assertEquals(0, servicio.segundosDeBloqueo("otro@test.com"));
    }
}
