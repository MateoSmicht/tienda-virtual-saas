package lumato.desarrolo.tiendavirtual;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Lo que usa el local todos los días: productos, ventas de mostrador, caja y pausa del servicio. Por HTTP, con H2. */
@SpringBootTest
@AutoConfigureMockMvc
class PanelAdminIntegracionTest {

    private static final long PAGO = 777L;

    @Autowired private MockMvc mvc;
    @Autowired private NegocioRepository negocios;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CategoriaRepository categorias;
    @Autowired private SubcategoriaRepository subcategorias;
    @Autowired private ProductoRepository productos;
    @Autowired private PedidoRepository pedidos;
    @Autowired private CajaRepository cajas;
    @Autowired private PedidoCleanupService limpieza;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;

    @MockitoBean private MercadoPagoGateway gateway;
    @MockitoBean private EmailService emailService;

    private final ObjectMapper json = new ObjectMapper();
    private Negocio negocio;
    private Usuario admin;
    private Subcategoria subcategoria;
    private Producto producto;

    @BeforeEach
    void setUp() {
        jdbc.update("UPDATE pedidos SET estado = 'CANCELADO' WHERE estado = 'PENDIENTE'");
        negocio = crearNegocio();
        admin = crearUsuario(negocio, Rol.ADMIN);
        subcategoria = crearSubcategoria(negocio);
        producto = crearProducto(1000, 10);
        when(gateway.crearPreferencia(any(), anyString())).thenReturn("https://mp.test/pagar");
        when(gateway.buscarPagos(anyString(), anyString())).thenReturn(List.of());
        when(gateway.obtenerPago(anyLong(), anyString())).thenReturn(Optional.empty());
    }

    // ---------- Productos ----------

    @Test
    void cadaVenta_guardaElCostoQueTeniaElProducto() throws Exception {
        abrirCaja();
        Pedido pedido = vender("EFECTIVO", 1);
        cambiarEstado(pedido, "PENDIENTE").andExpect(status().isOk()); // solo así se puede editar
        Producto otro = crearProducto(1000.0, 10);
        pedir(post("/api/pedidos/" + pedido.getId() + "/items?productoId=" + otro.getId() + "&cantidad=1"), admin, Map.of())
                .andExpect(status().isOk());

        assertEquals(List.of(500.0, 500.0), jdbc.queryForList(
                "SELECT costo_unitario FROM detalle_pedidos WHERE pedido_id = ?", Double.class, pedido.getId()));
    }

    @Test
    void elMismoCodigo_sirveEnDosTiendas_peroNoSeRepiteEnUna() throws Exception {
        String codigo = UUID.randomUUID().toString();
        altaProducto(admin, subcategoria, codigo).andExpect(status().is2xxSuccessful());

        Negocio otra = crearNegocio();
        altaProducto(crearUsuario(otra, Rol.ADMIN), crearSubcategoria(otra), codigo).andExpect(status().is2xxSuccessful());

        altaProducto(admin, subcategoria, codigo).andExpect(status().isConflict());
    }

    @Test
    void cargaRapida_guardaElPrecioDeVenta() throws Exception {
        pedir(put("/api/productos/" + producto.getId() + "/stock"), admin,
                Map.of("cantidad", 5, "precioCompra", 700, "precio", 1500)).andExpect(status().isOk());
        assertEquals(1500.0, releer(producto).getPrecio());
        assertEquals(15, releer(producto).getStock());

        // Solo cambia el precio: sin unidades nuevas
        pedir(put("/api/productos/" + producto.getId() + "/stock"), admin,
                Map.of("cantidad", 0, "precioCompra", 700, "precio", 1600)).andExpect(status().isOk());
        assertEquals(1600.0, releer(producto).getPrecio());
        assertEquals(15, releer(producto).getStock());

        // Sin precio (o en 0) queda el que tenía
        pedir(put("/api/productos/" + producto.getId() + "/stock"), admin,
                Map.of("cantidad", 1, "precioCompra", 700)).andExpect(status().isOk());
        assertEquals(1600.0, releer(producto).getPrecio());
    }

    @Test
    void productoSinCantidad_cuentaComoSinStock() throws Exception {
        Map<String, Object> datos = new HashMap<>(Map.of("nombre", "Perfume", "codigoBarra", producto.getCodigoBarra(),
                "precio", 1000, "ppp", 500, "controlarStock", true, "disponible", true, "subcategoria", Map.of("id", subcategoria.getId())));
        datos.put("stock", null);
        pedir(put("/api/productos/" + producto.getId()), admin, datos).andExpect(status().is2xxSuccessful());
        assertEquals(0, releer(producto).getStock());

        jdbc.update("UPDATE productos SET stock = NULL WHERE id = ?", producto.getId()); // los que ya quedaron así
        assertEquals(1, productos.contarSinStock(negocio.getId()));
    }

    // ---------- Ventas y caja ----------

    @Test
    void ventaDelLocal_noSeElimina_yAlAnularlaVuelveElStock() throws Exception {
        abrirCaja();
        Pedido venta = vender("EFECTIVO", 2);
        assertEquals(8, releer(producto).getStock());

        pedir(delete("/api/pedidos/" + venta.getId()), admin, null).andExpect(status().isConflict());
        assertTrue(pedidos.existsById(venta.getId()));

        cambiarEstado(venta, "CANCELADO").andExpect(status().isOk());
        assertEquals(10, releer(producto).getStock());
        pedir(delete("/api/pedidos/" + venta.getId()), admin, null).andExpect(status().isConflict());
    }

    @Test
    void pedidoWeb_soloSeEliminaSinCobrar() throws Exception {
        Usuario cliente = crearUsuario(negocio, Rol.CLIENTE);
        Pedido pedido = comprar(cliente, "TRANSFERENCIA", 1);

        cambiarEstado(pedido, "PAGADO").andExpect(status().isOk());
        pedir(delete("/api/pedidos/" + pedido.getId()), admin, null).andExpect(status().isConflict());

        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        pedir(delete("/api/pedidos/" + pedido.getId()), admin, null).andExpect(status().isNoContent());
        assertFalse(pedidos.existsById(pedido.getId()));
        assertEquals(10, releer(producto).getStock());
    }

    @Test
    void mercadoPagoEnMostrador_quedaPendienteHastaQuePaga_yEntraEnLaCaja() throws Exception {
        abrirCaja();
        Pedido venta = vender("MERCADO_PAGO", 2);
        assertEquals(EstadoPedido.PENDIENTE, venta.getEstado());
        assertEquals(10, releer(producto).getStock());

        pagar(venta);

        assertEquals(EstadoPedido.PAGADO, pedidos.findById(venta.getId()).orElseThrow().getEstado());
        assertEquals(8, releer(producto).getStock());
        verify(emailService, never()).enviarAvisoDeNuevoPedido(any());
        assertEquals(2000.0, cerrarCaja(0).getTotalMercadoPago());
    }

    @Test
    void mercadoPagoEnMostrador_siPagaDespuesDelCierre_actualizaElTurno() throws Exception {
        abrirCaja();
        Pedido venta = vender("MERCADO_PAGO", 1);
        Caja cerrada = cerrarCaja(0);
        assertEquals(0.0, cerrada.getTotalMercadoPago());

        pagar(venta);
        pagar(venta); // aviso repetido: no suma dos veces

        assertEquals(1000.0, cajas.findById(cerrada.getId()).orElseThrow().getTotalMercadoPago());
    }

    @Test
    void mercadoPagoEnMostrador_sinPagar_venceSolo() throws Exception {
        abrirCaja();
        Pedido venta = vender("MERCADO_PAGO", 1);
        jdbc.update("UPDATE pedidos SET fecha_pedido = ? WHERE id = ?", LocalDateTime.now().minusHours(2), venta.getId());

        limpieza.cancelarPedidosHuerfanos();

        assertEquals(EstadoPedido.CANCELADO, pedidos.findById(venta.getId()).orElseThrow().getEstado());
        assertEquals(10, releer(producto).getStock());
    }

    @Test
    void elCierre_guardaCadaMedioDePago_sinLasAnuladas() throws Exception {
        abrirCaja();
        vender("EFECTIVO", 1);
        vender("TRANSFERENCIA", 2);
        cambiarEstado(vender("TRANSFERENCIA", 1), "CANCELADO").andExpect(status().isOk());

        Caja caja = cerrarCaja(1000);

        assertEquals(1000.0, caja.getTotalEfectivo());
        assertEquals(2000.0, caja.getTotalTransferencia());
        assertEquals(0.0, caja.getTotalMercadoPago());
        assertEquals(0.0, caja.getDiferencia());
    }

    // ---------- Servicio pausado ----------

    @Test
    void negocioPausado_noEntraNiSigueUsandoLaSesion_yLaTiendaSeApaga() throws Exception {
        admin.setPassword(encoder.encode("clave-123"));
        usuarios.save(admin);
        login().andExpect(status().isOk());
        String publico = "/api/negocios/publico/datos?tiendaSlug=" + negocio.getSlug();
        mvc.perform(get(publico)).andExpect(status().isOk());

        pausar(false);

        login().andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("SERVICIO_PAUSADO"));
        pedir(get("/api/productos"), admin, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("SERVICIO_PAUSADO"));

        // La pausa de un negocio no toca a los demás, ni a quien entra sin sesión
        Negocio otro = crearNegocio();
        mvc.perform(get("/api/negocios/publico/datos?tiendaSlug=" + otro.getSlug())).andExpect(status().isOk());
        pedir(get("/api/productos"), crearUsuario(otro, Rol.ADMIN), null).andExpect(status().isOk());

        // El 403 lleva CORS: sin eso el panel no puede leer el motivo
        mvc.perform(get("/api/productos").header("Origin", "http://localhost:5173")
                        .header("Authorization", "Bearer " + JwtUtil.generateToken(admin)))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        assertNotEquals(200, mvc.perform(get(publico)).andReturn().getResponse().getStatus());

        pausar(null); // vacío no es pausado
        pedir(get("/api/productos"), admin, null).andExpect(status().isOk());
        pausar(true);
        login().andExpect(status().isOk());
    }

    // ---------- Ayudas ----------

    private void pausar(Boolean activo) {
        jdbc.update("UPDATE negocios SET activo = ? WHERE id = ?", activo, negocio.getId());
    }

    private ResultActions login() throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", admin.getEmail(), "password", "clave-123"))));
    }

    private ResultActions pedir(MockHttpServletRequestBuilder pedido, Usuario usuario, Object cuerpo) throws Exception {
        pedido.header("Authorization", "Bearer " + JwtUtil.generateToken(usuario));
        if (cuerpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
        return mvc.perform(pedido);
    }

    private ResultActions altaProducto(Usuario usuario, Subcategoria sub, String codigo) throws Exception {
        return pedir(post("/api/productos"), usuario, Map.of("nombre", "Coca", "codigoBarra", codigo, "precio", 100,
                "ppp", 50, "stock", 1, "controlarStock", true, "disponible", true, "subcategoria", Map.of("id", sub.getId())));
    }

    private void abrirCaja() throws Exception {
        pedir(post("/api/caja/abrir"), admin, Map.of("montoInicial", 0)).andExpect(status().is2xxSuccessful());
    }

    private Caja cerrarCaja(double monto) throws Exception {
        JsonNode r = json.readTree(pedir(put("/api/caja/cerrar?monto=" + monto), admin, null)
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString());
        return cajas.findById(r.get("id").asLong()).orElseThrow();
    }

    private Pedido vender(String metodo, int cantidad) throws Exception {
        return comprar(admin, metodo, cantidad);
    }

    private Pedido comprar(Usuario usuario, String metodo, int cantidad) throws Exception {
        JsonNode r = json.readTree(pedir(post("/api/pedidos"), usuario, Map.of("metodoPago", metodo,
                "items", List.of(Map.of("productoId", producto.getId(), "cantidad", cantidad))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return pedidos.findById(r.get("id").asLong()).orElseThrow();
    }

    private ResultActions cambiarEstado(Pedido pedido, String estado) throws Exception {
        return pedir(put("/api/pedidos/" + pedido.getId() + "/estado"), admin, Map.of("nuevoEstado", estado));
    }

    private void pagar(Pedido pedido) throws Exception {
        when(gateway.obtenerPago(eq(PAGO), anyString())).thenReturn(Optional.of(new PagoMercadoPago(PAGO,
                pedido.getMpReferencia(), "approved", "accredited", BigDecimal.valueOf(pedido.getTotal()), "ARS")));
        mvc.perform(post("/api/pagos/notificacion?type=payment&data.id=" + PAGO + "&negocioId=" + negocio.getId())
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"payment\",\"data\":{\"id\":\"" + PAGO + "\"}}"))
                .andExpect(status().isOk());
    }

    private Producto releer(Producto p) {
        return productos.findById(p.getId()).orElseThrow();
    }

    private Negocio crearNegocio() {
        Negocio n = new Negocio();
        n.setNombre("Local de prueba");
        n.setSlug("p-" + UUID.randomUUID());
        n.setEcommerceHabilitado(true);
        n.setMpAccessToken("APP_USR-prueba");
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

    private Subcategoria crearSubcategoria(Negocio n) {
        Categoria c = new Categoria();
        c.setNombre("Cat " + UUID.randomUUID());
        c.setNegocio(n);
        c = categorias.save(c);
        Subcategoria s = new Subcategoria();
        s.setNombre("Sub " + UUID.randomUUID());
        s.setCategoria(c);
        s.setNegocio(n);
        return subcategorias.save(s);
    }

    private Producto crearProducto(double precio, int stock) {
        Producto p = new Producto();
        p.setCodigoBarra(UUID.randomUUID().toString());
        p.setNombre("Perfume");
        p.setPrecio(precio);
        p.setPpp(500.0);
        p.setControlarStock(true);
        p.setStock(stock);
        p.setSubcategoria(subcategoria);
        p.setNegocio(negocio);
        return productos.save(p);
    }
}
