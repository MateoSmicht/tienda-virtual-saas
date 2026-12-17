package lumato.desarrolo.tiendavirtual.service;

import com.mercadopago.MercadoPagoConfig;
import com.mercadopago.net.MPHttpClient;
import com.mercadopago.net.MPResponse;
import com.mercadopago.exceptions.MPApiException;
import lumato.desarrolo.tiendavirtual.dto.PagoMercadoPago;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Usa el SDK real con respuestas HTTP simuladas: cubre las direcciones que se consultan y cómo se leen. */
class MercadoPagoGatewayTest {

    private static final String REF = "lumato-1-abc";
    private static final String PAGO = "{\"id\":1357142955,\"status\":\"approved\",\"status_detail\":\"accredited\","
            + "\"external_reference\":\"" + REF + "\",\"transaction_amount\":1600.5,\"currency_id\":\"ARS\"}";
    private static final String ORDEN = "{\"elements\":[{\"id\":77,\"status\":\"closed\",\"external_reference\":\"" + REF
            + "\",\"payments\":[{\"id\":1357142955,\"transaction_amount\":1600.5,\"status\":\"approved\",\"currency_id\":\"ARS\"}]}],"
            + "\"next_offset\":0,\"total\":1}";

    private final MercadoPagoGateway gateway = new MercadoPagoGateway();
    private final Map<String, String> respuestas = new HashMap<>();
    private final List<String> consultas = new ArrayList<>();
    private MPHttpClient original;

    @BeforeEach
    void setUp() {
        original = MercadoPagoConfig.getHttpClient();
        MercadoPagoConfig.setHttpClient(pedido -> {
            String ruta = pedido.getUri().replace("https://api.mercadopago.com", "");
            consultas.add(ruta);
            String cuerpo = respuestas.get(ruta.split("\\?")[0]);
            MPResponse r = new MPResponse(cuerpo == null ? 404 : "caido".equals(cuerpo) ? 500 : "prohibido".equals(cuerpo) ? 403 : 200, Map.of(), cuerpo == null ? "{}" : cuerpo);
            if (r.getStatusCode() != 200) throw new MPApiException("error", r);
            return r;
        });
        respuestas.put("/v1/payments/search", "{\"paging\":{\"total\":0,\"limit\":50,\"offset\":0},\"results\":[]}");
        respuestas.put("/merchant_orders/search", "{\"elements\":null,\"next_offset\":0,\"total\":0}");
    }

    @AfterEach
    void tearDown() {
        MercadoPagoConfig.setHttpClient(original);
    }

    @Test
    void elBuscadorRecibeReferenciaOrdenYFechas() {
        assertTrue(gateway.buscarPagos(REF, "T").isEmpty());
        String consulta = consultas.get(0);
        for (String p : List.of("external_reference=" + REF, "sort=date_created", "criteria=desc", "range=date_created",
                "begin_date=NOW-30DAYS", "end_date=NOW")) {
            assertTrue(consulta.contains(p), consulta);
        }
    }

    @Test
    void siElBuscadorNoLoMuestra_loEncuentraPorLaOrden() {
        respuestas.put("/merchant_orders/search", ORDEN);
        respuestas.put("/v1/payments/1357142955", PAGO);
        verificarPago(gateway.buscarPagos(REF, "T"));
    }

    @Test
    void siTampocoDevuelveElPago_valeLoQueDiceLaOrden() {
        respuestas.put("/merchant_orders/search", ORDEN);
        verificarPago(gateway.buscarPagos(REF, "T"));
    }

    @Test
    void siApareceEnLosDos_noSeDuplica() {
        respuestas.put("/v1/payments/search", "{\"results\":[" + PAGO + "]}");
        respuestas.put("/merchant_orders/search", ORDEN);
        verificarPago(gateway.buscarPagos(REF, "T"));
    }

    @Test
    void unaOrdenDeOtroPedido_seIgnora() {
        respuestas.put("/merchant_orders/search", ORDEN.replace(REF, "otro"));
        assertTrue(gateway.buscarPagos(REF, "T").isEmpty());
    }

    @Test
    void siUnaConsultaFalla_daError_enVezDeDecirQueNoHayPagos() {
        respuestas.put("/merchant_orders/search", "caido");
        assertThrows(IllegalStateException.class, () -> gateway.buscarPagos(REF, "T"));
    }

    @Test
    void siUnaConsultaFalla_peroLaOtraEncontroElPago_noSePierde() {
        respuestas.put("/v1/payments/search", "{\"results\":[" + PAGO + "]}");
        respuestas.put("/merchant_orders/search", "caido");
        verificarPago(gateway.buscarPagos(REF, "T"));

        respuestas.put("/v1/payments/search", "caido");
        respuestas.put("/merchant_orders/search", ORDEN);
        respuestas.put("/v1/payments/1357142955", "caido");
        verificarPago(gateway.buscarPagos(REF, "T"));
    }

    @Test
    void siLaCredencialNoPuedeVerOrdenes_valeElBuscadorDePagos() {
        respuestas.put("/merchant_orders/search", "prohibido");
        assertTrue(gateway.buscarPagos(REF, "T").isEmpty());

        respuestas.put("/v1/payments/search", "{\"results\":[" + PAGO + "]}");
        verificarPago(gateway.buscarPagos(REF, "T"));
    }

    @Test
    void siElBuscadorDePagosRechazaLaCredencial_daError() {
        respuestas.put("/v1/payments/search", "prohibido");
        respuestas.put("/merchant_orders/search", "prohibido");
        assertThrows(IllegalStateException.class, () -> gateway.buscarPagos(REF, "T"));
    }

    private void verificarPago(List<PagoMercadoPago> pagos) {
        assertEquals(1, pagos.size());
        PagoMercadoPago p = pagos.get(0);
        assertEquals(1357142955L, p.id());
        assertEquals(REF, p.referencia());
        assertTrue(p.aprobado());
        assertEquals(0, new BigDecimal("1600.5").compareTo(p.monto()));
    }
}
