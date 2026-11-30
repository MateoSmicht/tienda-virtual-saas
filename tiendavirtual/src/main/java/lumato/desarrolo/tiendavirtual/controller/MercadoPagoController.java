package lumato.desarrolo.tiendavirtual.controller;

import lumato.desarrolo.tiendavirtual.service.MercadoPagoService;
import lumato.desarrolo.tiendavirtual.service.PedidoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/pagos")
public class MercadoPagoController {

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private MercadoPagoService mercadoPagoService;

    @PostMapping("/notificacion")
    public ResponseEntity<Void> recibirNotificacion(
            @RequestBody(required = false) Map<String, Object> payload,
            @RequestParam Map<String, String> allParams) {

        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add("ngrok-skip-browser-warning", "true");

        try {
            System.out.println("📩 Notificación recibida de Mercado Pago");
            System.out.println("Parámetros URL: " + allParams);
            if (payload != null) {
                System.out.println("Payload body: " + payload);
            }

            String paymentId = null;
            Long negocioId = null;

            // 1. Extraemos el ID del negocio (SaaS multi-tenant)
            if (allParams.containsKey("negocioId")) {
                negocioId = Long.parseLong(allParams.get("negocioId"));
            }

            // 2. Filtramos notificaciones irrelevantes que no son de payment (ej: merchant_order)
            String topic = allParams.get("topic");
            String type = allParams.get("type");
            if (payload != null && payload.containsKey("type")) {
                type = payload.get("type").toString();
            }

            if ("merchant_order".equalsIgnoreCase(topic) || "merchant_order".equalsIgnoreCase(type)) {
                System.out.println("ℹ️ Notificación de merchant_order ignorada (se procesa evento payment).");
                return ResponseEntity.ok().headers(headers).build();
            }

            // 3. Extraemos el ID del pago de todos los formatos posibles de MP
            if (allParams.containsKey("id")) {
                paymentId = allParams.get("id");
            } else if (allParams.containsKey("data.id")) {
                paymentId = allParams.get("data.id");
            } else if (payload != null && payload.containsKey("data")) {
                Object dataObj = payload.get("data");
                if (dataObj instanceof Map) {
                    Map<?, ?> data = (Map<?, ?>) dataObj;
                    if (data.containsKey("id")) {
                        paymentId = data.get("id").toString();
                    }
                }
            }

            // 4. Validamos y procesamos
            if (paymentId != null && negocioId != null && !paymentId.equals("123456")) {
                System.out.println("🔎 Procesando pago ID: " + paymentId + " | Negocio ID: " + negocioId);
                mercadoPagoService.procesarNotificacion(Long.parseLong(paymentId), negocioId);
            } else if (negocioId == null) {
                System.err.println("⚠️ Notificación ignorada: falta el parámetro 'negocioId' en la URL del webhook.");
            }

        } catch (Exception e) {
            System.err.println("❌ Error en webhook Mercado Pago: " + e.getMessage());
            e.printStackTrace();
        }

        // Siempre devolvemos 200 OK para confirmar recepción a Mercado Pago
        return ResponseEntity.ok().headers(headers).build();
    }
}
