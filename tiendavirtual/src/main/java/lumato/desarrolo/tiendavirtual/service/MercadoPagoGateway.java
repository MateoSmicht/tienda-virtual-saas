package lumato.desarrolo.tiendavirtual.service;

import com.mercadopago.client.merchantorder.MerchantOrderClient;
import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.preference.PreferenceClient;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.core.MPRequestOptions;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.net.MPSearchRequest;
import com.mercadopago.resources.merchantorder.MerchantOrder;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import lumato.desarrolo.tiendavirtual.dto.PagoMercadoPago;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Único punto de contacto con la API de Mercado Pago. Siempre recibe el token del local:
 * no existe un token global, para que la plata nunca termine en la cuenta equivocada.
 */
@Component
public class MercadoPagoGateway {

    public String crearPreferencia(PreferenceRequest request, String token) {
        try {
            Preference preference = new PreferenceClient().create(request, opciones(token));
            return token.startsWith("TEST-") && preference.getSandboxInitPoint() != null
                    ? preference.getSandboxInitPoint()
                    : preference.getInitPoint();
        } catch (MPApiException | MPException e) {
            throw error("crear el link de pago", e);
        }
    }

    /** Vacío si Mercado Pago no conoce ese pago (por ejemplo, las notificaciones de prueba del panel). */
    public Optional<PagoMercadoPago> obtenerPago(Long paymentId, String token) {
        try {
            return Optional.of(convertir(new PaymentClient().get(paymentId, opciones(token))));
        } catch (MPApiException e) {
            if (e.getStatusCode() == 404) return Optional.empty();
            throw error("consultar el pago " + paymentId, e);
        } catch (MPException e) {
            throw error("consultar el pago " + paymentId, e);
        }
    }

    /**
     * Todos los pagos de un pedido. Junta dos consultas porque vimos pagos aprobados que el buscador de pagos
     * no mostraba; las órdenes de MP también guardan sus pagos. Si una consulta falla, solo se acepta el
     * resultado cuando la otra encontró un pago aprobado: si no, "no hay pagos" podría ser falso.
     */
    public List<PagoMercadoPago> buscarPagos(String referencia, String token) {
        Map<Long, PagoMercadoPago> pagos = new LinkedHashMap<>();
        RuntimeException falla = null;
        try {
            buscarEnPagos(referencia, token).forEach(p -> pagos.put(p.id(), p));
        } catch (MPApiException | MPException e) {
            falla = error("buscar los pagos de " + referencia, e);
        }
        try {
            for (PagoMercadoPago deLaOrden : buscarEnOrdenes(referencia, token)) {
                if (pagos.containsKey(deLaOrden.id())) continue;
                pagos.put(deLaOrden.id(), deLaOrden);
                // El pago en sí es el dato más completo; si MP no lo devuelve, vale lo que dice la orden
                obtenerPago(deLaOrden.id(), token).ifPresent(p -> pagos.put(p.id(), p));
            }
        } catch (MPApiException e) {
            // 401/403: MP no habilita esta consulta para la credencial (pasa con las TEST). No es una caída:
            // vale lo que haya contestado el buscador de pagos
            if (e.getStatusCode() != 401 && e.getStatusCode() != 403) {
                falla = error("buscar las órdenes de " + referencia, e);
            }
        } catch (MPException e) {
            falla = error("buscar las órdenes de " + referencia, e);
        } catch (IllegalStateException e) {
            falla = e;
        }
        if (falla != null && pagos.values().stream().noneMatch(PagoMercadoPago::aprobado)) throw falla;
        return List.copyOf(pagos.values());
    }

    private List<PagoMercadoPago> buscarEnPagos(String referencia, String token) throws MPException, MPApiException {
        // Orden y rango de fechas figuran como obligatorios en la documentación de MP
        MPSearchRequest busqueda = MPSearchRequest.builder().limit(50).offset(0)
                .filters(Map.of(
                        "external_reference", referencia,
                        "sort", "date_created",
                        "criteria", "desc",
                        "range", "date_created",
                        "begin_date", "NOW-30DAYS",
                        "end_date", "NOW"))
                .build();
        List<Payment> pagos = new PaymentClient().search(busqueda, opciones(token)).getResults();
        return pagos == null ? List.of() : pagos.stream().map(this::convertir).toList();
    }

    private List<PagoMercadoPago> buscarEnOrdenes(String referencia, String token) throws MPException, MPApiException {
        MPSearchRequest busqueda = MPSearchRequest.builder().limit(50).offset(0)
                .filters(Map.of("external_reference", referencia))
                .build();
        List<MerchantOrder> ordenes = new MerchantOrderClient().search(busqueda, opciones(token)).getElements();
        if (ordenes == null) return List.of();
        return ordenes.stream()
                .filter(o -> referencia.equals(o.getExternalReference()) && o.getPayments() != null)
                .flatMap(o -> o.getPayments().stream())
                .map(p -> new PagoMercadoPago(p.getId(), referencia, p.getStatus(), p.getStatusDetails(),
                        p.getTransactionAmount(), p.getCurrencyId()))
                .toList();
    }

    private PagoMercadoPago convertir(Payment p) {
        return new PagoMercadoPago(p.getId(), p.getExternalReference(), p.getStatus(), p.getStatusDetail(),
                p.getTransactionAmount(), p.getCurrencyId());
    }

    private MPRequestOptions opciones(String token) {
        return MPRequestOptions.builder()
                .accessToken(token)
                .connectionTimeout(10000)
                .connectionRequestTimeout(10000)
                .socketTimeout(15000)
                .build();
    }

    // El detalle técnico va al log; hacia afuera sale un mensaje que cualquiera entiende
    private RuntimeException error(String accion, Exception e) {
        String detalle = e.getMessage();
        if (e instanceof MPApiException api && api.getApiResponse() != null) {
            detalle = "HTTP " + api.getStatusCode() + " " + api.getApiResponse().getContent();
        }
        System.err.println("❌ Mercado Pago, error al " + accion + ": " + detalle);
        return new IllegalStateException(
                "Mercado Pago no está disponible en este momento. Probá de nuevo o elegí otro medio de pago.", e);
    }
}
