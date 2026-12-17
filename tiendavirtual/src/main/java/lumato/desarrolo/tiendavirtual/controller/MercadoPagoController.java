package lumato.desarrolo.tiendavirtual.controller;

import lumato.desarrolo.tiendavirtual.dto.EstadoPagoDTO;
import lumato.desarrolo.tiendavirtual.service.AuthService;
import lumato.desarrolo.tiendavirtual.service.MercadoPagoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/pagos")
public class MercadoPagoController {

    @Autowired
    private MercadoPagoService mercadoPagoService;

    @Autowired
    private AuthService authService;

    /**
     * Avisos de Mercado Pago. 200 = recibido (o no nos interesa); 500 = falló, y MP lo vuelve a mandar
     * más tarde. Nunca responder 200 ante un error: se perdería el pago.
     */
    @PostMapping("/notificacion")
    public ResponseEntity<Void> recibirNotificacion(
            @RequestBody(required = false) Map<String, Object> payload,
            @RequestParam Map<String, String> params) {

        Object tipo = payload != null && payload.get("type") != null ? payload.get("type")
                : params.getOrDefault("type", params.get("topic"));
        if (tipo != null && !"payment".equalsIgnoreCase(tipo.toString())) {
            return ResponseEntity.ok().build(); // merchant_order y otros: no hacen falta
        }

        Long negocioId = aNumero(params.get("negocioId"));
        Long paymentId = aNumero(idDelPago(payload, params));
        if (negocioId == null || paymentId == null) {
            System.err.println("⚠️ Aviso de Mercado Pago ignorado: falta el pago o la tienda.");
            return ResponseEntity.ok().build();
        }

        try {
            mercadoPagoService.procesarNotificacion(paymentId, negocioId);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            System.err.println("❌ Error al procesar el pago " + paymentId + " (MP va a reintentar): " + e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    /** Lo llama la tienda cuando el cliente vuelve de Mercado Pago. */
    @PostMapping("/pedidos/{pedidoId}/verificar")
    public EstadoPagoDTO verificarPago(
            @PathVariable Long pedidoId,
            @RequestParam(required = false) String paymentId,
            @RequestHeader("Authorization") String authHeader) {
        Long usuarioId = authService.obtenerUsuarioDelToken(authHeader).getId();
        return mercadoPagoService.verificarPago(pedidoId, aNumero(paymentId), usuarioId);
    }

    private static Object idDelPago(Map<String, Object> payload, Map<String, String> params) {
        if (params.containsKey("data.id")) return params.get("data.id");
        if (params.containsKey("id")) return params.get("id");
        return payload != null && payload.get("data") instanceof Map<?, ?> data ? data.get("id") : null;
    }

    private static Long aNumero(Object valor) {
        try {
            return valor == null ? null : Long.valueOf(valor.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
