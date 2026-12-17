package lumato.desarrolo.tiendavirtual;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mercadopago.client.preference.PreferenceRequest;
import lumato.desarrolo.tiendavirtual.dto.PagoMercadoPago;
import lumato.desarrolo.tiendavirtual.model.*;
import lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido;
import lumato.desarrolo.tiendavirtual.model.enums.Rol;
import lumato.desarrolo.tiendavirtual.repository.*;
import lumato.desarrolo.tiendavirtual.service.EmailService;
import lumato.desarrolo.tiendavirtual.service.MercadoPagoGateway;
import lumato.desarrolo.tiendavirtual.service.PedidoCleanupService;
import lumato.desarrolo.tiendavirtual.utils.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Recorre el pago completo por HTTP, con seguridad y base de datos reales (H2).
 * Lo único simulado son las respuestas de Mercado Pago y el envío de mails.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PagoMercadoPagoIntegracionTest {

    private static final String TOKEN_MP = "APP_USR-token-de-la-tienda";
    private static final long PAGO = 9001L;

    @Autowired private MockMvc mvc;
    @Autowired private NegocioRepository negocios;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CategoriaRepository categorias;
    @Autowired private SubcategoriaRepository subcategorias;
    @Autowired private ProductoRepository productos;
    @Autowired private PedidoRepository pedidos;
    @Autowired private CajaRepository cajas;
    @Autowired private PedidoCleanupService limpieza;
    @Autowired private JdbcTemplate jdbc;

    @MockitoBean private MercadoPagoGateway gateway;
    @MockitoBean private EmailService emailService;

    private final ObjectMapper json = new ObjectMapper();

    private Negocio negocio;
    private Usuario cliente;
    private Usuario admin;
    private Producto producto;

    @BeforeEach
    void setUp() {
        // Que la limpieza no toque los pedidos que dejaron los otros tests
        jdbc.update("UPDATE pedidos SET estado = 'CANCELADO' WHERE estado = 'PENDIENTE'");

        negocio = crearNegocio(TOKEN_MP);
        cliente = crearUsuario(negocio, Rol.CLIENTE);
        admin = crearUsuario(negocio, Rol.ADMIN);
        producto = crearProducto(negocio, 1500.50, 10);

        when(gateway.crearPreferencia(any(), anyString())).thenReturn("https://mp.test/pagar");
        when(gateway.buscarPagos(anyString(), anyString())).thenReturn(List.of());
        when(gateway.obtenerPago(anyLong(), anyString())).thenReturn(Optional.empty());
    }

    // ---------- Crear el pedido ----------

    @Test
    void alComprar_devuelveElLink_yNoTocaElStockNiAvisaAlLocal() throws Exception {
        Pedido pedido = comprar(2);

        assertEquals(EstadoPedido.PENDIENTE, pedido.getEstado());
        assertEquals(10, stock());
        assertNotNull(pedido.getMpReferencia());
        long minutos = Duration.between(LocalDateTime.now(), pedido.getMpLinkVence()).toSeconds();
        assertTrue(minutos > 29 * 60 && minutos <= 30 * 60, "El link vence a los 30 minutos");
        verify(emailService, never()).enviarAvisoDeNuevoPedido(any());
    }

    @Test
    void laPreferencia_llevaMontoReferenciaVencimientoYTokenDeLaTienda() throws Exception {
        Pedido pedido = comprar(2);

        PreferenceRequest pref = preferenciaEnviada();
        assertEquals(0, new BigDecimal("3001.00").compareTo(pref.getItems().get(0).getUnitPrice()));
        assertEquals(pedido.getMpReferencia(), pref.getExternalReference());
        assertEquals(30, Duration.between(pref.getExpirationDateFrom(), pref.getExpirationDateTo()).toMinutes());
        assertTrue(pref.getBackUrls().getSuccess().endsWith("/pago/exito?pedido=" + pedido.getId()));
    }

    @Test
    void comprandoEnLocalhost_vuelveALocalhost_sinAvisosNiRegresoAutomatico() throws Exception {
        comprarDesde("http://mitienda.localhost:5173", 1).andExpect(status().isCreated());

        PreferenceRequest pref = preferenciaEnviada();
        assertTrue(pref.getBackUrls().getSuccess().startsWith("http://mitienda.localhost:5173/pago/exito"));
        assertNull(pref.getAutoReturn());
        assertNull(pref.getNotificationUrl());
    }

    @Test
    void comprandoEnLaTienda_vuelveALaTienda_conRegresoAutomatico() throws Exception {
        comprarDesde("https://mitienda.lumatosystem.com.ar", 1).andExpect(status().isCreated());

        PreferenceRequest pref = preferenciaEnviada();
        assertTrue(pref.getBackUrls().getFailure().startsWith("https://mitienda.lumatosystem.com.ar/pago/fallo"));
        assertEquals("approved", pref.getAutoReturn());
    }

    @Test
    void tiendaSinToken_rechazaElPago_yNoDejaPedidoColgado() throws Exception {
        negocio.setMpAccessToken("  ");
        negocios.save(negocio);
        long antes = pedidos.count();

        comprarDesde(null, 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("no tiene habilitado Mercado Pago")));

        assertEquals(antes, pedidos.count());
        verify(gateway, never()).crearPreferencia(any(), anyString());
    }

    @Test
    void siMercadoPagoFallaAlCrearElLink_noQuedaPedido() throws Exception {
        when(gateway.crearPreferencia(any(), anyString())).thenThrow(new IllegalStateException("MP caído"));
        long antes = pedidos.count();

        comprarDesde(null, 1).andExpect(status().isBadRequest());

        assertEquals(antes, pedidos.count());
    }

    // ---------- Avisos de Mercado Pago ----------

    @Test
    void pagoAprobado_marcaPagado_descuentaStock_yAvisaAlLocal() throws Exception {
        Pedido pedido = comprar(2);
        mpResponde(pago(pedido, "approved", "3001.00"));

        avisar().andExpect(status().isOk());

        Pedido actualizado = releer(pedido);
        assertEquals(EstadoPedido.PAGADO, actualizado.getEstado());
        assertEquals(PAGO, actualizado.getMpPaymentId());
        assertNull(actualizado.getAlertaPago());
        assertEquals(8, stock());
        assertEquals(1, movimientosDeStock());
        verify(emailService, times(1)).enviarAvisoDeNuevoPedido(any());
    }

    @Test
    void avisoRepetido_noDescuentaDosVeces() throws Exception {
        Pedido pedido = comprar(2);
        mpResponde(pago(pedido, "approved", "3001.00"));

        for (int i = 0; i < 4; i++) avisar().andExpect(status().isOk());

        assertEquals(8, stock());
        assertEquals(1, movimientosDeStock());
        verify(emailService, times(1)).enviarAvisoDeNuevoPedido(any());
    }

    @Test
    void avisosSimultaneos_yClienteVolviendo_descuentanUnaSolaVez() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            producto = crearProducto(negocio, 1500.50, 10);
            Pedido pedido = comprar(2);
            mpResponde(pago(pedido, "approved", "3001.00"));

            ExecutorService hilos = Executors.newFixedThreadPool(8);
            CountDownLatch largada = new CountDownLatch(1);
            List<Future<Integer>> resultados = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                boolean esCliente = i % 2 == 0;
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    ResultActions r = esCliente ? verificar(pedido, cliente) : avisar();
                    return r.andReturn().getResponse().getStatus();
                }));
            }
            largada.countDown();
            for (Future<Integer> r : resultados) assertEquals(200, r.get(30, TimeUnit.SECONDS));
            hilos.shutdown();

            assertEquals(EstadoPedido.PAGADO, releer(pedido).getEstado());
            assertEquals(8, stock());
            assertEquals(1, movimientosDeStock());
        }
        verify(emailService, times(5)).enviarAvisoDeNuevoPedido(any());
    }

    @Test
    void montoDistinto_noLoDaPorPagado_yAlerta() throws Exception {
        Pedido pedido = comprar(2);
        mpResponde(pago(pedido, "approved", "10.00"));

        avisar().andExpect(status().isOk());

        Pedido actualizado = releer(pedido);
        assertEquals(EstadoPedido.PENDIENTE, actualizado.getEstado());
        assertTrue(actualizado.getAlertaPago().contains("Se cobraron $10.00"));
        assertEquals(10, stock());

        envejecer(pedido, 60);
        limpieza.cancelarPedidosHuerfanos();
        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado(), "Con plata cobrada nunca se cancela solo");
    }

    @Test
    void pagoPendienteORechazado_noCambiaElPedido() throws Exception {
        Pedido pedido = comprar(1);
        for (String estado : List.of("pending", "in_process", "rejected", "cancelled")) {
            mpResponde(pago(pedido, estado, "1500.50"));
            avisar().andExpect(status().isOk());
        }
        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado());
        assertNull(releer(pedido).getMpPaymentId());
        assertEquals(10, stock());
    }

    @Test
    void siMercadoPagoNoResponde_devuelve500ParaQueReintente_yDespuesSeAcredita() throws Exception {
        Pedido pedido = comprar(1);
        when(gateway.obtenerPago(eq(PAGO), anyString())).thenThrow(new IllegalStateException("MP caído"));
        avisar().andExpect(status().isInternalServerError());
        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado());

        reset(gateway);
        mpResponde(pago(pedido, "approved", "1500.50"));
        avisar().andExpect(status().isOk());
        assertEquals(EstadoPedido.PAGADO, releer(pedido).getEstado());
    }

    @Test
    void pedidoYaEntregado_noRetrocedeNiDescuentaDeNuevo() throws Exception {
        Pedido pedido = comprar(2);
        cambiarEstado(pedido, "ENTREGADO").andExpect(status().isOk());
        assertEquals(8, stock());

        mpResponde(pago(pedido, "approved", "3001.00"));
        avisar().andExpect(status().isOk());

        assertEquals(EstadoPedido.ENTREGADO, releer(pedido).getEstado());
        assertEquals(PAGO, releer(pedido).getMpPaymentId());
        assertEquals(8, stock());
    }

    @Test
    void pagoDeUnPedidoCancelado_quedaCancelado_conAlerta() throws Exception {
        Pedido pedido = comprar(2);
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        mpResponde(pago(pedido, "approved", "3001.00"));

        avisar().andExpect(status().isOk());

        assertEquals(EstadoPedido.CANCELADO, releer(pedido).getEstado());
        assertTrue(releer(pedido).getAlertaPago().contains("ya estaba cancelado"));
        assertEquals(10, stock());
    }

    @Test
    void segundoPagoDelMismoPedido_alertaParaDevolverlo() throws Exception {
        Pedido pedido = comprar(1);
        mpResponde(pago(pedido, "approved", "1500.50"));
        avisar();
        mpResponde(new PagoMercadoPago(PAGO, pedido.getMpReferencia(), "approved", "accredited",
                new BigDecimal("1500.50"), "ARS"));
        when(gateway.obtenerPago(eq(PAGO + 1), anyString())).thenReturn(Optional.of(new PagoMercadoPago(PAGO + 1,
                pedido.getMpReferencia(), "approved", "accredited", new BigDecimal("1500.50"), "ARS")));
        mvc.perform(post("/api/pagos/notificacion?type=payment&data.id=" + (PAGO + 1) + "&negocioId=" + negocio.getId()))
                .andExpect(status().isOk());

        assertEquals(PAGO, releer(pedido).getMpPaymentId());
        assertTrue(releer(pedido).getAlertaPago().contains("más de una vez"));
        assertEquals(9, stock());
    }

    @Test
    void devolucionYContracargo_alertanAlLocal() throws Exception {
        Pedido pedido = comprar(1);
        mpResponde(pago(pedido, "approved", "1500.50"));
        avisar();
        mpResponde(pago(pedido, "refunded", "1500.50"));
        avisar();
        avisar();
        mpResponde(pago(pedido, "charged_back", "1500.50"));
        avisar();

        String alerta = releer(pedido).getAlertaPago();
        assertTrue(alerta.contains("devuelto") && alerta.contains("contracargo"));
        assertEquals(2, alerta.split("\n").length, "La misma alerta no se repite");
    }

    @Test
    void sinStockAlAcreditarse_registraLaVenta_yAlerta_yCancelarDevuelveLoJusto() throws Exception {
        Pedido pedido = comprar(2);
        jdbc.update("UPDATE productos SET stock = 1 WHERE id = ?", producto.getId());
        mpResponde(pago(pedido, "approved", "3001.00"));

        avisar().andExpect(status().isOk());

        assertEquals(EstadoPedido.PAGADO, releer(pedido).getEstado());
        assertTrue(releer(pedido).getAlertaPago().contains("No hay stock suficiente"));
        assertEquals(-1, stock());

        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        assertEquals(1, stock());
    }

    @Test
    void productoSinControlDeStock_sePagaSinTocarElStock() throws Exception {
        jdbc.update("UPDATE productos SET controlar_stock = false, stock = null WHERE id = ?", producto.getId());
        Pedido pedido = comprar(3);
        mpResponde(pago(pedido, "approved", "4501.50"));

        avisar().andExpect(status().isOk());

        assertEquals(EstadoPedido.PAGADO, releer(pedido).getEstado());
        assertNull(releer(pedido).getAlertaPago());
    }

    @Test
    void ventaDeMostradorSinCliente_pagadaDespues_quedaANombreDelCajero() throws Exception {
        Caja caja = new Caja();
        caja.setIdUsuario(admin.getId());
        caja.setNegocio(negocio);
        caja = cajas.save(caja);
        Pedido pedido = comprar(1);
        jdbc.update("UPDATE pedidos SET usuario_id = NULL, caja_id = ? WHERE id = ?", caja.getId(), pedido.getId());
        mpResponde(pago(pedido, "approved", "1500.50"));

        avisar().andExpect(status().isOk());

        assertEquals(EstadoPedido.PAGADO, releer(pedido).getEstado());
        assertEquals(admin.getId(), jdbc.queryForObject("SELECT usuario_id FROM movimiento_stock WHERE producto_id = ?",
                Long.class, producto.getId()));
    }

    // ---------- Seguridad ----------

    @Test
    void avisoFalso_conUnPagoQueMercadoPagoNoConoce_noHaceNada() throws Exception {
        Pedido pedido = comprar(1);
        avisar().andExpect(status().isOk());
        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado());
    }

    @Test
    void pagoHechoEnOtraTienda_noPagaEstePedido() throws Exception {
        Pedido pedido = comprar(1);
        Negocio otra = crearNegocio("APP_USR-otra");
        mpResponde(pago(pedido, "approved", "1500.50"));

        mvc.perform(post("/api/pagos/notificacion?type=payment&data.id=" + PAGO + "&negocioId=" + otra.getId()))
                .andExpect(status().isOk());

        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado());
        verify(gateway).obtenerPago(PAGO, "APP_USR-otra");
    }

    @Test
    void verificar_soloElDuenioDelPedido_yConSesion() throws Exception {
        Pedido pedido = comprar(1);
        mvc.perform(post("/api/pagos/pedidos/" + pedido.getId() + "/verificar")).andExpect(status().is4xxClientError());
        verificar(pedido, crearUsuario(negocio, Rol.CLIENTE)).andExpect(status().isNotFound());
        verificar(pedido, cliente).andExpect(status().isOk());
    }

    @Test
    void verificar_conElNumeroDePagoDeOtroPedido_noLoDaPorPagado() throws Exception {
        Pedido pagado = comprar(1);
        Pedido impago = comprar(1);
        mpResponde(pago(pagado, "approved", "1500.50"));

        verificar(impago, cliente).andExpect(jsonPath("$.situacion").value("SIN_PAGAR"));
        assertEquals(EstadoPedido.PENDIENTE, releer(impago).getEstado());
    }

    @Test
    void losDatosInternosDelPago_noSalenEnLaApi() throws Exception {
        Pedido pedido = comprar(1);
        String cuerpo = mvc.perform(get("/api/pedidos").header("Authorization", sesion(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(cuerpo.contains(pedido.getMpReferencia()));
        assertFalse(cuerpo.contains(TOKEN_MP));
    }

    // ---------- El cliente vuelve a la tienda ----------

    @Test
    void alVolver_confirmaElPagoAunqueNoHayaLlegadoElAviso() throws Exception {
        Pedido pedido = comprar(1);
        mpResponde(pago(pedido, "approved", "1500.50")); // por id ya está; el buscador todavía no lo muestra

        verificar(pedido, cliente).andExpect(jsonPath("$.situacion").value("PAGADO"))
                .andExpect(jsonPath("$.linkDePago").doesNotExist());

        assertEquals(EstadoPedido.PAGADO, releer(pedido).getEstado());
        assertEquals(9, stock());
    }

    @Test
    void alVolverSinPagar_devuelveElMismoLinkParaReintentar() throws Exception {
        Pedido pedido = comprar(1);
        verificar(pedido, cliente).andExpect(jsonPath("$.situacion").value("SIN_PAGAR"))
                .andExpect(jsonPath("$.linkDePago").value("https://mp.test/pagar"));
        misPedidos().andExpect(jsonPath("$.content[0].linkDePago").value("https://mp.test/pagar"));

        jdbc.update("UPDATE pedidos SET mp_link_vence = ? WHERE id = ?", LocalDateTime.now().minusMinutes(1), pedido.getId());
        verificar(pedido, cliente).andExpect(jsonPath("$.linkDePago").doesNotExist());
        misPedidos().andExpect(jsonPath("$.content[0].linkDePago").doesNotExist());
    }

    @Test
    void alVolverDeUnPedidoYaCancelado_quePago_avisaQueEstaEnRevision() throws Exception {
        Pedido pedido = comprar(1);
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        mpResponde(pago(pedido, "approved", "1500.50"));

        verificar(pedido, cliente).andExpect(jsonPath("$.situacion").value("EN_REVISION"));
        assertNotNull(releer(pedido).getAlertaPago());
    }

    @Test
    void alVolverConPagoEnProceso_informaPendiente() throws Exception {
        Pedido pedido = comprar(1);
        mpResponde(pago(pedido, "in_process", "1500.50"));
        verificar(pedido, cliente).andExpect(jsonPath("$.situacion").value("PENDIENTE"));
    }

    @Test
    void siPagaYNoVuelveNiLlegaElAviso_seAcreditaSolo() throws Exception {
        Pedido pagado = comprar(2);
        Pedido impago = comprar(1);
        when(gateway.buscarPagos(eq(pagado.getMpReferencia()), eq(TOKEN_MP)))
                .thenReturn(List.of(pago(pagado, "rejected", "3001.00"),
                        new PagoMercadoPago(PAGO + 5, pagado.getMpReferencia(), "approved", "accredited", new BigDecimal("3001.00"), "ARS")));

        limpieza.confirmarPagosPendientes();
        limpieza.confirmarPagosPendientes();

        assertEquals(EstadoPedido.PAGADO, releer(pagado).getEstado());
        assertEquals(EstadoPedido.PENDIENTE, releer(impago).getEstado());
        assertEquals(8, stock());
        misPedidos().andExpect(jsonPath("$.content[?(@.id == " + pagado.getId() + ")].estado").value("PAGADO"));
    }

    @Test
    void siFallaLaConsultaDeUnPedido_losDemasSeAcreditanIgual() throws Exception {
        Pedido conError = comprar(1);
        Pedido pagado = comprar(1);
        when(gateway.buscarPagos(eq(conError.getMpReferencia()), anyString())).thenThrow(new IllegalStateException("MP caído"));
        when(gateway.buscarPagos(eq(pagado.getMpReferencia()), anyString())).thenReturn(List.of(pago(pagado, "approved", "1500.50")));

        limpieza.confirmarPagosPendientes();

        assertEquals(EstadoPedido.PENDIENTE, releer(conError).getEstado());
        assertEquals(EstadoPedido.PAGADO, releer(pagado).getEstado());
    }

    // ---------- Vencimiento ----------

    @Test
    void vencidoSinPagar_seCancela_peroNoAntesDeTiempo() throws Exception {
        Pedido pedido = comprar(1);
        envejecer(pedido, 33);
        limpieza.cancelarPedidosHuerfanos();
        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado());

        envejecer(pedido, 36);
        limpieza.cancelarPedidosHuerfanos();
        assertEquals(EstadoPedido.CANCELADO, releer(pedido).getEstado());
    }

    @Test
    void vencidoPeroPagado_conElAvisoPerdido_seRecupera() throws Exception {
        Pedido pedido = comprar(2);
        when(gateway.buscarPagos(eq(pedido.getMpReferencia()), eq(TOKEN_MP)))
                .thenReturn(List.of(pago(pedido, "approved", "3001.00")));
        envejecer(pedido, 60);

        limpieza.cancelarPedidosHuerfanos();

        assertEquals(EstadoPedido.PAGADO, releer(pedido).getEstado());
        assertEquals(8, stock());
    }

    @Test
    void vencidoConPagoEnProceso_oSinRespuestaDeMP_espera() throws Exception {
        Pedido pedido = comprar(1);
        envejecer(pedido, 60);

        when(gateway.buscarPagos(anyString(), anyString())).thenReturn(List.of(pago(pedido, "in_process", "1500.50")));
        limpieza.cancelarPedidosHuerfanos();
        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado());

        when(gateway.buscarPagos(anyString(), anyString())).thenThrow(new IllegalStateException("MP caído"));
        limpieza.cancelarPedidosHuerfanos();
        assertEquals(EstadoPedido.PENDIENTE, releer(pedido).getEstado());

        envejecer(pedido, 25 * 60);
        limpieza.cancelarPedidosHuerfanos();
        assertEquals(EstadoPedido.CANCELADO, releer(pedido).getEstado());
        assertNotNull(releer(pedido).getAlertaPago());
    }

    // ---------- Panel ----------

    @Test
    void conElLinkAbierto_noSePuedeCambiarElPedido() throws Exception {
        Pedido pedido = comprar(2);
        mvc.perform(delete("/api/pedidos/" + pedido.getId() + "/items/" + producto.getId())
                .header("Authorization", sesion(admin))).andExpect(status().is5xxServerError());
        assertEquals(3001.0, releer(pedido).getTotal());
    }

    // ---------- Ayudas ----------

    private Pedido comprar(int cantidad) throws Exception {
        String cuerpo = comprarDesde(null, cantidad).andExpect(status().isCreated())
                .andExpect(jsonPath("$.linkDePago").value("https://mp.test/pagar"))
                .andReturn().getResponse().getContentAsString();
        JsonNode respuesta = json.readTree(cuerpo);
        return pedidos.findById(respuesta.get("id").asLong()).orElseThrow();
    }

    private ResultActions comprarDesde(String origen, int cantidad) throws Exception {
        var pedido = post("/api/pedidos").header("Authorization", sesion(cliente))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"metodoPago\":\"MERCADO_PAGO\",\"items\":[{\"productoId\":" + producto.getId()
                        + ",\"cantidad\":" + cantidad + "}]}");
        if (origen != null) pedido.header("Origin", origen);
        return mvc.perform(pedido);
    }

    private ResultActions avisar() throws Exception {
        return mvc.perform(post("/api/pagos/notificacion?type=payment&data.id=" + PAGO + "&negocioId=" + negocio.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"payment\",\"data\":{\"id\":\"" + PAGO + "\"}}"));
    }

    private ResultActions verificar(Pedido pedido, Usuario usuario) throws Exception {
        return mvc.perform(post("/api/pagos/pedidos/" + pedido.getId() + "/verificar?paymentId=" + PAGO)
                .header("Authorization", sesion(usuario)));
    }

    private ResultActions misPedidos() throws Exception {
        return mvc.perform(get("/api/pedidos/mis-pedidos").header("Authorization", sesion(cliente)));
    }

    private ResultActions cambiarEstado(Pedido pedido, String estado) throws Exception {
        return mvc.perform(put("/api/pedidos/" + pedido.getId() + "/estado").header("Authorization", sesion(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"" + estado + "\"}"));
    }

    private PagoMercadoPago pago(Pedido pedido, String estado, String monto) {
        return new PagoMercadoPago(PAGO, pedido.getMpReferencia(), estado, "detalle", new BigDecimal(monto), "ARS");
    }

    private void mpResponde(PagoMercadoPago pago) {
        when(gateway.obtenerPago(eq(pago.id()), anyString())).thenReturn(Optional.of(pago));
    }

    private PreferenceRequest preferenciaEnviada() {
        ArgumentCaptor<PreferenceRequest> captor = ArgumentCaptor.forClass(PreferenceRequest.class);
        verify(gateway).crearPreferencia(captor.capture(), eq(TOKEN_MP));
        return captor.getValue();
    }

    private Pedido releer(Pedido pedido) {
        return pedidos.findById(pedido.getId()).orElseThrow();
    }

    private Integer stock() {
        return productos.findById(producto.getId()).orElseThrow().getStock();
    }

    private Integer movimientosDeStock() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE producto_id = ?", Integer.class, producto.getId());
    }

    private void envejecer(Pedido pedido, int minutos) {
        jdbc.update("UPDATE pedidos SET fecha_pedido = ? WHERE id = ?", LocalDateTime.now().minusMinutes(minutos), pedido.getId());
    }

    private String sesion(Usuario usuario) {
        return "Bearer " + JwtUtil.generateToken(usuario);
    }

    private Negocio crearNegocio(String token) {
        Negocio n = new Negocio();
        n.setNombre("Tienda de prueba");
        n.setSlug("t-" + UUID.randomUUID());
        n.setEcommerceHabilitado(true);
        n.setMpAccessToken(token);
        return negocios.save(n);
    }

    private Usuario crearUsuario(Negocio n, Rol rol) {
        Usuario u = new Usuario();
        u.setNombre("Ana");
        u.setApellido("Prueba");
        u.setEmail(UUID.randomUUID() + "@test.com");
        u.setPassword("hash");
        u.setRol(rol);
        u.setNegocio(n);
        return usuarios.save(u);
    }

    private Producto crearProducto(Negocio n, double precio, int stock) {
        Categoria c = new Categoria();
        c.setNombre("Cat " + UUID.randomUUID());
        c.setNegocio(n);
        c = categorias.save(c);
        Subcategoria s = new Subcategoria();
        s.setNombre("Sub " + UUID.randomUUID());
        s.setCategoria(c);
        s.setNegocio(n);
        s = subcategorias.save(s);
        Producto p = new Producto();
        p.setCodigoBarra(UUID.randomUUID().toString());
        p.setNombre("Perfume");
        p.setPrecio(precio);
        p.setControlarStock(true);
        p.setStock(stock);
        p.setSubcategoria(s);
        p.setNegocio(n);
        return productos.save(p);
    }
}
