package lumato.desarrolo.tiendavirtual.service;

import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.preference.*;
import com.mercadopago.core.MPRequestOptions;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import lumato.desarrolo.tiendavirtual.model.MovimientoStock;
import lumato.desarrolo.tiendavirtual.model.Negocio;
import lumato.desarrolo.tiendavirtual.model.Pedido;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.TipoMovimientoStock;
import lumato.desarrolo.tiendavirtual.repository.MovimientoStockRepository;
import lumato.desarrolo.tiendavirtual.repository.NegocioRepository;
import lumato.desarrolo.tiendavirtual.repository.PedidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class MercadoPagoServiceImp implements MercadoPagoService {

    @Value("${mercado.pago.webhook.url:https://tienda-backend-654q.onrender.com}")
    private String webhookUrl;

    @Value("${mercado.pago.frontend.url:https://tienda-frontend-hocm.onrender.com}")
    private String defaultFrontendUrl;

    @Value("${mercadopago.access.token:}")
    private String globalAccessToken;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ProductoService productoService;

    @Autowired
    private NegocioRepository negocioRepository;

    @Autowired
    private MovimientoStockRepository movimientoStockRepository;

    @Override
    public String crearLinkDePago(Pedido pedido) {
        return crearLinkDePago(pedido, null);
    }

    @Override
    public String crearLinkDePago(Pedido pedido, String origin) {
        try {
            // 1. Obtenemos el token del dueño del negocio
            Negocio negocio = pedido.getNegocio();
            String tokenDelLocal = (negocio != null) ? negocio.getMpAccessToken() : null;

            if (tokenDelLocal == null || tokenDelLocal.trim().isEmpty()) {
                tokenDelLocal = globalAccessToken;
            }

            if (tokenDelLocal == null || tokenDelLocal.trim().isEmpty()) {
                System.err.println("❌ El negocio " + (negocio != null ? negocio.getNombre() : "desconocido") + " no tiene configurado su token de Mercado Pago.");
                throw new IllegalStateException("El local no tiene configuradas las credenciales de cobro de Mercado Pago.");
            }

            PreferenceClient client = new PreferenceClient();

            List<PreferenceItemRequest> items = new ArrayList<>();
            PreferenceItemRequest item = PreferenceItemRequest.builder()
                    .id("PEDIDO-" + pedido.getId())
                    .title("Compra en " + (negocio != null ? negocio.getNombre() : "Tienda Virtual") + " - Pedido #" + pedido.getId())
                    .description("Artículos de carrito web - Pedido #" + pedido.getId())
                    .categoryId("retail")
                    .quantity(1)
                    .unitPrice(BigDecimal.valueOf(pedido.getTotal()).setScale(2, RoundingMode.HALF_UP))
                    .currencyId("ARS")
                    .build();
            items.add(item);

            List<PreferencePaymentTypeRequest> excludedPaymentTypes = new ArrayList<>();
            excludedPaymentTypes.add(PreferencePaymentTypeRequest.builder().id("ticket").build());
            excludedPaymentTypes.add(PreferencePaymentTypeRequest.builder().id("atm").build());

            PreferencePaymentMethodsRequest paymentMethods = PreferencePaymentMethodsRequest.builder()
                    .excludedPaymentTypes(excludedPaymentTypes)
                    .build();

            // Webhook multi-tenant con negocioId en URL
            String urlNotificacion = webhookUrl.replaceAll("/+$", "") + "/api/pagos/notificacion?negocioId=" + (negocio != null ? negocio.getId() : "");

            // URL del frontend para retorno del comprador (backUrls)
            String baseUrl = defaultFrontendUrl.replaceAll("/+$", "");
            if (origin != null && !origin.trim().isEmpty() && !origin.contains("localhost") && !origin.contains("127.0.0.1")) {
                baseUrl = origin.replaceAll("/+$", "");
            }

            PreferenceBackUrlsRequest backUrls = PreferenceBackUrlsRequest.builder()
                    .success(baseUrl + "/pago/exito")
                    .failure(baseUrl + "/pago/fallo")
                    .pending(baseUrl + "/pago/pendiente")
                    .build();

            OffsetDateTime ahora = OffsetDateTime.now();
            OffsetDateTime vencimiento = ahora.plusHours(24);

            PreferenceRequest request = PreferenceRequest.builder()
                    .items(items)
                    .paymentMethods(paymentMethods)
                    .backUrls(backUrls)
                    .autoReturn("approved")
                    .notificationUrl(urlNotificacion)
                    .externalReference(pedido.getId().toString())
                    .expires(true)
                    .expirationDateFrom(ahora)
                    .expirationDateTo(vencimiento)
                    .build();

            // Usamos el token DEL LOCAL
            MPRequestOptions options = MPRequestOptions.builder()
                    .accessToken(tokenDelLocal.trim())
                    .build();

            Preference preference = client.create(request, options);

            String initPoint = preference.getInitPoint();
            if (tokenDelLocal.startsWith("TEST-") && preference.getSandboxInitPoint() != null) {
                initPoint = preference.getSandboxInitPoint();
            }

            System.out.println("✅ Preferencia de Mercado Pago generada con éxito para Pedido #" + pedido.getId() + ": " + initPoint);
            return initPoint;

        } catch (MPApiException apiException) {
            String errorDetail = (apiException.getApiResponse() != null)
                    ? apiException.getApiResponse().getContent()
                    : apiException.getMessage();
            System.err.println("❌ Error de la API de Mercado Pago [Status " + apiException.getStatusCode() + "]: " + errorDetail);
            apiException.printStackTrace();
            throw new RuntimeException("Error pasarela Mercado Pago (" + apiException.getStatusCode() + "): " + errorDetail);
        } catch (MPException e) {
            System.err.println("❌ Error interno de la librería de Mercado Pago: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("Error interno pasarela Mercado Pago: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("❌ Error inesperado al crear link de Mercado Pago: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("Error inesperado en Mercado Pago: " + e.getMessage());
        }
    }

    @Override
    public void procesarNotificacion(Long paymentId, Long negocioId) {
        try {
            // 1. Buscamos el negocio para saber con qué token verificar el pago
            Negocio negocio = negocioRepository.findById(negocioId)
                    .orElseThrow(() -> new RuntimeException("Negocio ID " + negocioId + " no encontrado en webhook"));

            String tokenDelLocal = negocio.getMpAccessToken();
            if (tokenDelLocal == null || tokenDelLocal.trim().isEmpty()) {
                tokenDelLocal = globalAccessToken;
            }

            if (tokenDelLocal == null || tokenDelLocal.trim().isEmpty()) {
                System.err.println("⚠️ Negocio " + negocio.getNombre() + " no tiene token de MP configurado para verificar el pago " + paymentId);
                return;
            }

            PaymentClient client = new PaymentClient();

            // 2. Le preguntamos a MP por el estado del pago usando el token de ese local
            MPRequestOptions options = MPRequestOptions.builder()
                    .accessToken(tokenDelLocal.trim())
                    .build();

            Payment payment = client.get(paymentId, options);

            System.out.println("💳 Estado del pago MP #" + paymentId + ": " + payment.getStatus() + " (Detalle: " + payment.getStatusDetail() + ")");

            if ("approved".equals(payment.getStatus())) {
                if (payment.getExternalReference() == null) {
                    System.err.println("⚠️ Payment " + paymentId + " no tiene externalReference asociada.");
                    return;
                }

                Long idPedido = Long.parseLong(payment.getExternalReference());

                // 3. Blindaje de seguridad: Buscamos el pedido asegurando que sea de ESE negocio
                Pedido pedido = pedidoRepository.findByIdAndNegocioId(idPedido, negocioId)
                        .orElseThrow(() -> new RuntimeException("Pedido " + idPedido + " no encontrado o no pertenece al negocio " + negocioId));

                if (pedido.getEstado() != EstadoPedido.PAGADO) {
                    pedido.setEstado(EstadoPedido.PAGADO);
                    System.out.println("📦 Descontando stock del pedido #" + idPedido);

                    pedido.getDetalles().forEach(detalle -> {
                        try {
                            productoService.descontarStock(
                                    detalle.getProducto().getId(),
                                    detalle.getCantidad()
                            );
                            MovimientoStock egresoWeb = new MovimientoStock();
                            egresoWeb.setFecha(LocalDateTime.now());
                            egresoWeb.setProducto(detalle.getProducto());
                            egresoWeb.setCantidad(-detalle.getCantidad()); // Negativo explícito
                            egresoWeb.setTipo(TipoMovimientoStock.VENTA);

                            egresoWeb.setUsuario(pedido.getUsuario());
                            egresoWeb.setNegocio(negocio);
                            egresoWeb.setDetalle("Venta online aprobada por pasarela Mercado Pago. Pedido #" + idPedido);

                            movimientoStockRepository.save(egresoWeb);
                        } catch (Exception e) {
                            System.err.println("⚠️ Alerta de stock para " + detalle.getProducto().getNombre() + ": " + e.getMessage());
                        }
                    });

                    pedidoRepository.save(pedido);
                    System.out.println("✅ Base de Datos actualizada: Pedido #" + idPedido + " -> PAGADO");
                }
            }
        } catch (Exception e) {
            System.err.println("❌ Error al procesar webhook de Mercado Pago: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
