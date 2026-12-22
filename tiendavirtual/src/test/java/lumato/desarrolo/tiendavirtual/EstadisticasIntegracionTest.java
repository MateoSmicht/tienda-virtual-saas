package lumato.desarrolo.tiendavirtual;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lumato.desarrolo.tiendavirtual.model.*;
import lumato.desarrolo.tiendavirtual.model.enums.*;
import lumato.desarrolo.tiendavirtual.repository.*;
import lumato.desarrolo.tiendavirtual.utils.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Los números de Inicio y Estadísticas, por HTTP y con H2. */
@SpringBootTest
@AutoConfigureMockMvc
class EstadisticasIntegracionTest {

    // Un lunes a domingo cualquiera, lejos de hoy
    private static final LocalDate LUNES = LocalDate.of(2025, 3, 10);

    @Autowired private MockMvc mvc;
    @Autowired private NegocioRepository negocios;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CategoriaRepository categorias;
    @Autowired private SubcategoriaRepository subcategorias;
    @Autowired private ProductoRepository productos;
    @Autowired private PedidoRepository pedidos;
    @Autowired private MovimientoStockRepository movimientos;
    @Autowired private JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();
    private Negocio negocio;
    private Usuario admin;
    private Subcategoria bebidas;

    @BeforeEach
    void setUp() {
        negocio = crearNegocio();
        admin = crearUsuario(negocio);
        bebidas = crearSubcategoria("Bebidas");
    }

    @Test
    void soloCuentaLoCobrado_yComparaConElPeriodoAnterior() throws Exception {
        Producto coca = crearProducto("Coca", 1000, 600.0, 50, bebidas);
        venta(coca, 2, LUNES.atTime(10, 0), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L);
        venta(coca, 1, LUNES.plusDays(6).atTime(23, 30), EstadoPedido.ENTREGADO, MetodoPago.MERCADO_PAGO, null);
        venta(coca, 5, LUNES.atTime(11, 0), EstadoPedido.PENDIENTE, MetodoPago.TRANSFERENCIA, null);
        venta(coca, 5, LUNES.atTime(11, 0), EstadoPedido.CANCELADO, MetodoPago.EFECTIVO, 1L);
        venta(coca, 4, LUNES.minusDays(1).atTime(12, 0), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L);
        venta(coca, 9, LUNES.minusDays(8).atTime(12, 0), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L);

        JsonNode r = periodo(LUNES, LUNES.plusDays(6));

        assertEquals(3000, r.at("/actual/vendido").asDouble());
        assertEquals(2, r.at("/actual/ventas").asInt());
        assertEquals(3, r.at("/actual/unidades").asInt());
        assertEquals(1500, r.at("/actual/ticketPromedio").asDouble());
        assertEquals(1200, r.at("/actual/ganancia").asDouble());
        assertEquals(40, r.at("/actual/margen").asDouble());
        assertFalse(r.at("/actual/costoEstimado").asBoolean());
        assertEquals(4000, r.at("/anterior/vendido").asDouble());

        assertEquals("DIA", r.get("agrupadoPor").asText());
        assertEquals(7, r.get("serie").size());
        assertEquals("10/3", r.at("/serie/0/etiqueta").asText());
        assertEquals("lunes 10 de marzo", r.at("/serie/0/detalle").asText());
        assertEquals(800, r.at("/serie/0/ganancia").asDouble());
        assertEquals(1000, r.at("/serie/6/vendido").asDouble());
        assertEquals("EFECTIVO", r.at("/mediosDePago/0/nombre").asText());
        assertEquals("ONLINE", r.at("/canales/1/nombre").asText());
        assertEquals(1, r.at("/ventasPorHora/23").asInt());
    }

    @Test
    void laGanancia_usaElCostoDelMomento_yAvisaLoQueFalta() throws Exception {
        Producto coca = crearProducto("Coca", 1000, 600.0, 50, bebidas);
        Producto sinCosto = crearProducto("Suelto", 300, null, 50, crearSubcategoria("Varios"));
        venta(coca, 1, LUNES.atTime(10, 0), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L);
        venta(sinCosto, 1, LUNES.atTime(10, 0), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L);
        jdbc.update("UPDATE productos SET ppp = 900 WHERE id = ?", coca.getId()); // aumentó el proveedor

        JsonNode r = periodo(LUNES, LUNES);
        assertEquals(1300, r.at("/actual/vendido").asDouble());
        assertEquals(400, r.at("/actual/ganancia").asDouble());
        assertEquals(40, r.at("/actual/margen").asDouble());
        assertEquals(300, r.at("/actual/sinCosto").asDouble());
        assertEquals("HORA", r.get("agrupadoPor").asText());
        assertEquals(24, r.get("serie").size());
        assertEquals(1, r.get("masGanancia").size());
        assertEquals("Bebidas", r.at("/categorias/0/nombre").asText());

        // Venta vieja, de antes de que se guardara el costo: usa el actual y lo avisa
        jdbc.update("UPDATE detalle_pedidos SET costo_unitario = NULL WHERE producto_id = ?", coca.getId());
        r = periodo(LUNES, LUNES);
        assertEquals(100, r.at("/actual/ganancia").asDouble());
        assertTrue(r.at("/actual/costoEstimado").asBoolean());

        JsonNode historial = pedir("/api/estadisticas/producto/" + sinCosto.getId());
        assertEquals(1, historial.get("totalVendido").asInt());
        assertTrue(historial.get("totalGanancia").isNull());
    }

    @Test
    void periodosLargos_vanPorSemana_yLosInvalidosSeRechazan() throws Exception {
        Producto coca = crearProducto("Coca", 1000, 600.0, 50, bebidas);
        venta(coca, 1, LUNES.plusDays(2).atTime(10, 0), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L);

        JsonNode r = periodo(LUNES.plusDays(1), LUNES.plusDays(90)); // arranca un martes
        assertEquals("SEMANA", r.get("agrupadoPor").asText());
        assertEquals(1000, r.at("/serie/0/vendido").asDouble());
        assertTrue(r.get("anterior").isNull()); // no había ventas para comparar
        assertEquals("Semana del 11/3 al 16/3", r.at("/serie/0/detalle").asText());

        mvc.perform(pedido("/api/estadisticas/periodo?desde=2025-03-10&hasta=2025-03-09")).andExpect(status().isBadRequest());
        mvc.perform(pedido("/api/estadisticas/periodo?desde=2020-01-01&hasta=2025-03-09")).andExpect(status().isBadRequest());
    }

    @Test
    void inicio_muestraLoPendiente_yLoQueSeEstaPorTerminar() throws Exception {
        LocalDateTime ahora = LocalDateTime.now();
        Producto justo = crearProducto("Se termina", 1000, 600.0, 3, bebidas);
        Producto sobra = crearProducto("Sobra", 1000, 600.0, 500, bebidas);
        Producto agotado = crearProducto("Agotado", 1000, 600.0, 0, bebidas);
        venta(justo, 14, ahora.minusDays(3), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L); // 1 por día: alcanza para 3
        venta(sobra, 14, ahora.minusDays(3), EstadoPedido.ENTREGADO, MetodoPago.EFECTIVO, null);
        venta(agotado, 1, ahora.minusDays(3), EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null); // web sin entregar
        venta(sobra, 2, ahora.minusDays(1), EstadoPedido.PENDIENTE, MetodoPago.TRANSFERENCIA, null);
        venta(sobra, 2, ahora, EstadoPedido.PENDIENTE, MetodoPago.MERCADO_PAGO, null); // se resuelve solo

        JsonNode r = pedir("/api/estadisticas/inicio");

        assertEquals(1, r.get("porPreparar").asInt());
        assertEquals(1, r.get("porCobrar").asInt());
        assertEquals(2000, r.get("montoPorCobrar").asDouble());
        assertEquals(0, r.at("/hoy/ventas").asInt());
        assertEquals(2, r.get("porReponerTotal").asInt());
        assertEquals("Agotado", r.at("/porReponer/0/nombre").asText());
        assertEquals("Se termina", r.at("/porReponer/1/nombre").asText());
        assertEquals(3, r.at("/porReponer/1/diasRestantes").asInt());

        assertEquals(1, pedir("/api/pedidos?estado=PAGADO&soloWeb=true").get("totalElements").asInt());
        assertEquals(2, pedir("/api/pedidos?estado=PAGADO").get("totalElements").asInt());
        assertEquals(0, pedir("/api/pedidos?conAlerta=true").get("totalElements").asInt());
    }

    @Test
    void stockParado_soloLoQueNoSeMueveHaceTiempo() throws Exception {
        movimiento(crearProducto("Quieto", 1000, 500.0, 10, bebidas), LocalDateTime.now().minusDays(90));
        Producto activo = crearProducto("Activo", 1000, 500.0, 10, bebidas);
        movimiento(activo, LocalDateTime.now().minusDays(90));
        movimiento(activo, LocalDateTime.now().minusDays(2));
        crearProducto("Recién cargado", 1000, 500.0, 10, bebidas);

        JsonNode r = pedir("/api/estadisticas/stock-parado");
        assertEquals(1, r.get("cantidad").asInt());
        assertEquals("Quieto", r.at("/productos/0/nombre").asText());
        assertEquals(5000, r.get("totalInvertido").asDouble());
    }

    @Test
    void cadaTiendaVeSoloLoSuyo_yElCostoNoSaleEnLosPedidos() throws Exception {
        Producto coca = crearProducto("Coca", 1000, 600.0, 50, bebidas);
        venta(coca, 1, LocalDateTime.now().minusMinutes(1), EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L);
        assertFalse(pedir("/api/pedidos").toString().contains("costoUnitario"));

        admin = crearUsuario(crearNegocio());
        JsonNode r = pedir("/api/estadisticas/inicio");
        assertEquals(0, r.at("/mes/vendido").asDouble());
        assertTrue(r.at("/mes/ganancia").isNull());
        assertEquals(0, r.get("porReponerTotal").asInt());
    }

    // ---------- Ayudas ----------

    private JsonNode periodo(LocalDate desde, LocalDate hasta) throws Exception {
        return pedir("/api/estadisticas/periodo?desde=" + desde + "&hasta=" + hasta);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder pedido(String url) {
        return get(url).header("Authorization", "Bearer " + JwtUtil.generateToken(admin)).accept(MediaType.APPLICATION_JSON);
    }

    private JsonNode pedir(String url) throws Exception {
        return json.readTree(mvc.perform(pedido(url)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void venta(Producto producto, int cantidad, LocalDateTime fecha, EstadoPedido estado, MetodoPago metodo, Long cajaId) {
        Pedido p = new Pedido();
        p.setNegocio(negocio);
        p.setEstado(estado);
        p.setMetodoPago(metodo);
        p.setCajaId(cajaId);
        p.setTotal(producto.getPrecio() * cantidad);
        DetallePedido d = new DetallePedido();
        d.setProducto(producto);
        d.setCantidad(cantidad);
        d.setPrecioUnitario(producto.getPrecio());
        d.setNegocio(negocio);
        d.guardarCosto();
        p.addDetalle(d);
        Long id = pedidos.save(p).getId();
        jdbc.update("UPDATE pedidos SET fecha_pedido = ? WHERE id = ?", fecha, id); // al crear siempre pone la de ahora
    }

    private void movimiento(Producto producto, LocalDateTime fecha) {
        MovimientoStock m = new MovimientoStock();
        m.setProducto(producto);
        m.setFecha(fecha);
        m.setCantidad(-1);
        m.setTipo(TipoMovimientoStock.VENTA);
        m.setUsuario(admin);
        m.setNegocio(negocio);
        movimientos.save(m);
    }

    private Negocio crearNegocio() {
        Negocio n = new Negocio();
        n.setNombre("Local");
        n.setSlug("e-" + UUID.randomUUID());
        return negocios.save(n);
    }

    private Usuario crearUsuario(Negocio n) {
        Usuario u = new Usuario();
        u.setNombre("Ana");
        u.setApellido("Prueba");
        u.setEmail(UUID.randomUUID() + "@test.com");
        u.setPassword("hash");
        u.setRol(Rol.ADMIN);
        u.setNegocio(n);
        return usuarios.save(u);
    }

    private Subcategoria crearSubcategoria(String categoria) {
        Categoria c = new Categoria();
        c.setNombre(categoria);
        c.setNegocio(negocio);
        c = categorias.save(c);
        Subcategoria s = new Subcategoria();
        s.setNombre("Sub");
        s.setCategoria(c);
        s.setNegocio(negocio);
        return subcategorias.save(s);
    }

    private Producto crearProducto(String nombre, double precio, Double costo, int stock, Subcategoria sub) {
        Producto p = new Producto();
        p.setCodigoBarra(UUID.randomUUID().toString());
        p.setNombre(nombre);
        p.setPrecio(precio);
        p.setPpp(costo);
        p.setControlarStock(true);
        p.setStock(stock);
        p.setSubcategoria(sub);
        p.setNegocio(negocio);
        return productos.save(p);
    }
}
