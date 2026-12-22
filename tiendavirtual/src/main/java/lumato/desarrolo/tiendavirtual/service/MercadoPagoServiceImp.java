package lumato.desarrolo.tiendavirtual.service;

import com.mercadopago.client.preference.*;
import jakarta.persistence.EntityNotFoundException;
import lumato.desarrolo.tiendavirtual.dto.EstadoPagoDTO;
import lumato.desarrolo.tiendavirtual.dto.PagoMercadoPago;
import lumato.desarrolo.tiendavirtual.model.Negocio;
import lumato.desarrolo.tiendavirtual.model.Pedido;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.MetodoPago;
import lumato.desarrolo.tiendavirtual.repository.NegocioRepository;
import lumato.desarrolo.tiendavirtual.repository.PedidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class MercadoPagoServiceImp implements MercadoPagoService {

    /** Tiempo que tiene el cliente para pagar. */
    public static final int MINUTOS_PARA_PAGAR = 30;

    @Value("${mercado.pago.webhook.url:https://lumatosystem.com.ar}")
    private String webhookUrl = "https://lumatosystem.com.ar";

    @Value("${app.base.domain:lumatosystem.com.ar}")
    private String baseDomain = "lumatosystem.com.ar";

    @Value("${app.base.scheme:https}")
    private String baseScheme = "https";

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private NegocioRepository negocioRepository;

    @Autowired
    private MercadoPagoGateway gateway;

    @Autowired
    private RegistroPagoService registroPago;

    @Autowired
    private EmailService emailService;

    private final Map<Long, String> ultimaRespuesta = new ConcurrentHashMap<>();

    @Override
    public String crearLinkDePago(Pedido pedido, String origin) {
        Negocio negocio = pedido.getNegocio();
        String token = tokenDe(negocio);
        if (token == null) {
            throw new IllegalStateException("Esta tienda no tiene habilitado Mercado Pago. Elegí otro medio de pago.");
        }

        // Referencia única: el número de pedido solo podría repetirse entre tiendas o con la base de pruebas
        String referencia = "lumato-" + pedido.getId() + "-" + UUID.randomUUID().toString().substring(0, 13);

        PreferenceItemRequest item = PreferenceItemRequest.builder()
                .id("PEDIDO-" + pedido.getId())
                .title("Compra en " + negocio.getNombre() + " - Pedido #" + pedido.getId())
                .description("Artículos de carrito web - Pedido #" + pedido.getId())
                .categoryId("retail")
                .quantity(1)
                .unitPrice(BigDecimal.valueOf(pedido.getTotal()).setScale(2, RoundingMode.HALF_UP))
                .currencyId("ARS")
                .build();

        // Sin pagos en efectivo (Rapipago, etc.): tardan días y el pedido vence en minutos
        PreferencePaymentMethodsRequest mediosDePago = PreferencePaymentMethodsRequest.builder()
                .excludedPaymentTypes(List.of(
                        PreferencePaymentTypeRequest.builder().id("ticket").build(),
                        PreferencePaymentTypeRequest.builder().id("atm").build()))
                .build();

        String tienda = urlDeLaTienda(negocio, origin);
        String parametro = "?pedido=" + pedido.getId();
        OffsetDateTime ahora = OffsetDateTime.now();

        // MP rechaza el regreso automático y los avisos si la dirección no es https (ej: en local): van en null
        PreferenceRequest request = PreferenceRequest.builder()
                .items(List.of(item))
                .paymentMethods(mediosDePago)
                .backUrls(PreferenceBackUrlsRequest.builder()
                        .success(tienda + "/pago/exito" + parametro)
                        .failure(tienda + "/pago/fallo" + parametro)
                        .pending(tienda + "/pago/pendiente" + parametro)
                        .build())
                .autoReturn(tienda.startsWith("https://") ? "approved" : null)
                .notificationUrl(urlDelAviso(negocio, tienda))
                .externalReference(referencia)
                .expires(true)
                .expirationDateFrom(ahora)
                .expirationDateTo(ahora.plusMinutes(MINUTOS_PARA_PAGAR))
                .build();

        String link = gateway.crearPreferencia(request, token);
        if (link == null) {
            throw new IllegalStateException("Mercado Pago no devolvió el link de pago. Probá de nuevo.");
        }

        pedido.setMpReferencia(referencia);
        pedido.setMpLink(link);
        pedido.setMpLinkVence(LocalDateTime.now().plusMinutes(MINUTOS_PARA_PAGAR));
        return link;
    }

    @Override
    public void procesarNotificacion(Long paymentId, Long negocioId) {
        String token = tokenDe(negocioRepository.findById(negocioId).orElse(null));
        if (token == null) {
            System.err.println("⚠️ Aviso de MP ignorado: la tienda " + negocioId + " no existe o no tiene Mercado Pago.");
            return;
        }
        // El aviso no es confiable (cualquiera puede llamar a esa URL): solo vale lo que responde MP
        gateway.obtenerPago(paymentId, token).ifPresentOrElse(
                pago -> registrar(pago, negocioId),
                () -> System.out.println("ℹ️ Mercado Pago no reconoce el pago " + paymentId + ": aviso ignorado."));
    }

    @Override
    public EstadoPagoDTO verificarPago(Long pedidoId, Long paymentId, Long usuarioId) {
        Pedido pedido = buscarDelCliente(pedidoId, usuarioId);
        boolean enProceso = false;

        // También si ya se canceló: si resulta que lo pagó, queda la alerta para el local
        boolean sinPagar = pedido.getEstado() == EstadoPedido.PENDIENTE || pedido.getEstado() == EstadoPedido.CANCELADO;
        if (sinPagar && pedido.getMpPaymentId() == null) {
            enProceso = consultarPagos(pedido, paymentId);
            pedido = buscarDelCliente(pedidoId, usuarioId);
        }

        String situacion;
        if (pedido.getEstado() == EstadoPedido.PAGADO || pedido.getEstado() == EstadoPedido.ENTREGADO) {
            situacion = "PAGADO";
        } else if (pedido.getMpPaymentId() != null) {
            situacion = "EN_REVISION";
        } else if (pedido.getEstado() == EstadoPedido.CANCELADO) {
            situacion = "CANCELADO";
        } else {
            situacion = enProceso ? "PENDIENTE" : "SIN_PAGAR";
        }
        String link = "SIN_PAGAR".equals(situacion) ? pedido.linkDePagoVigente() : null;
        return new EstadoPagoDTO(pedidoId, situacion, pedido.getTotal(), link);
    }

    @Override
    public void actualizarPago(Pedido pedido) {
        consultarPagos(pedido, null);
    }

    @Override
    public void resolverVencido(Pedido pedido) {
        String alerta = null;

        if (pedido.getMpReferencia() != null && tokenDe(pedido.getNegocio()) != null) {
            try {
                if (consultarPagos(pedido, null)) return; // MP todavía lo está procesando
            } catch (RuntimeException e) {
                // Sin respuesta de MP no se cancela: se reintenta en la próxima pasada, hasta 24 horas
                if (pedido.getFechaPedido().isAfter(LocalDateTime.now().minusHours(24))) return;
                alerta = "Se canceló sin poder confirmar con Mercado Pago si fue pagado. Revisalo en tu cuenta.";
            }
        }
        registroPago.cancelarPorVencimiento(pedido.getId(), pedido.getNegocio().getId(), alerta);
    }

    /** Trae de MP los pagos del pedido y los registra. Devuelve true si alguno sigue en proceso. */
    private boolean consultarPagos(Pedido pedido, Long paymentId) {
        String token = tokenDe(pedido.getNegocio());
        String referencia = pedido.getMpReferencia();
        if (token == null || referencia == null) return false;

        List<PagoMercadoPago> pagos = new ArrayList<>(gateway.buscarPagos(referencia, token));
        // El buscador de MP puede tardar unos segundos en mostrar un pago nuevo; por id aparece al instante
        if (paymentId != null && pagos.stream().noneMatch(p -> paymentId.equals(p.id()))) {
            gateway.obtenerPago(paymentId, token)
                    .filter(p -> referencia.equals(p.referencia()))
                    .ifPresent(pagos::add);
        }

        registrarRespuesta(pedido, pagos, token);

        Long negocioId = pedido.getNegocio().getId();
        pagos.stream().filter(p -> !p.rechazado()).forEach(p -> registrar(p, negocioId));
        return pagos.stream().anyMatch(PagoMercadoPago::enProceso);
    }

    // Deja en la consola lo que contestó MP, solo cuando cambia: se consulta cada pocos segundos
    private void registrarRespuesta(Pedido pedido, List<PagoMercadoPago> pagos, String token) {
        String respuesta = pagos.isEmpty() ? "ningún pago" : pagos.stream()
                .map(p -> "pago " + p.id() + " " + p.estado() + " (" + p.detalle() + ") $" + p.monto())
                .collect(Collectors.joining(", "));
        if (respuesta.equals(ultimaRespuesta.put(pedido.getId(), respuesta))) return;
        System.out.println("🔎 Mercado Pago, pedido #" + pedido.getId() + " [" + pedido.getMpReferencia() + ", token "
                + (token.startsWith("TEST-") ? "TEST" : "APP_USR") + "]: " + respuesta);
    }

    private void registrar(PagoMercadoPago pago, Long negocioId) {
        registroPago.registrar(pago, negocioId).ifPresent(pedido -> {
            if (pedido.getCajaId() != null) return; // venta del mostrador: el local ya la conoce
            try {
                emailService.enviarAvisoDeNuevoPedido(pedido);
            } catch (Exception e) {
                System.err.println("No se pudo avisar por mail el pedido #" + pedido.getId() + ": " + e.getMessage());
            }
        });
    }

    private Pedido buscarDelCliente(Long pedidoId, Long usuarioId) {
        return pedidoRepository.buscarDelCliente(pedidoId, usuarioId, MetodoPago.MERCADO_PAGO)
                .orElseThrow(() -> new EntityNotFoundException("Pedido no encontrado."));
    }

    private static String tokenDe(Negocio negocio) {
        String token = negocio == null ? null : negocio.getMpAccessToken();
        return token == null || token.isBlank() ? null : token.trim();
    }

    /** A dónde vuelve el comprador: el sitio desde el que compró, si es del sistema; si no, el de la tienda. */
    private String urlDeLaTienda(Negocio negocio, String origin) {
        if (origin != null) {
            try {
                URI uri = URI.create(origin.trim());
                String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
                boolean esDelSistema = "https".equals(uri.getScheme())
                        && (host.equals(baseDomain) || host.endsWith("." + baseDomain));
                if (esDelSistema || esLocal(host)) {
                    return uri.getScheme() + "://" + uri.getRawAuthority();
                }
            } catch (IllegalArgumentException e) {
                // origen mal formado: se usa la dirección de la tienda
            }
        }
        String slug = negocio.getSlug();
        return baseScheme + "://" + (slug == null || slug.isBlank() ? "" : slug + ".") + baseDomain;
    }

    /** null = sin avisos. Comprando desde localhost no se usa el servidor real: no conoce esos pedidos. */
    private String urlDelAviso(Negocio negocio, String tienda) {
        String base = webhookUrl.trim().replaceAll("/+$", "");
        if (!base.startsWith("https://")) return null;
        if (esLocal(URI.create(tienda).getHost()) && base.endsWith(baseDomain)) return null;
        return base + "/api/pagos/notificacion?negocioId=" + negocio.getId();
    }

    private static boolean esLocal(String host) {
        return host != null && (host.equals("localhost") || host.endsWith(".localhost") || host.equals("127.0.0.1"));
    }
}
