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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Preparar pedidos online en el local y comprando en el mayorista, por HTTP y con H2. */
@SpringBootTest
@AutoConfigureMockMvc
class PickingIntegracionTest {

    @Autowired private MockMvc mvc;
    @Autowired private NegocioRepository negocios;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CategoriaRepository categorias;
    @Autowired private SubcategoriaRepository subcategorias;
    @Autowired private ProductoRepository productos;
    @Autowired private PedidoRepository pedidos;
    @Autowired private JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();
    private Negocio negocio;
    private Usuario admin;
    private Producto coca;   // controla stock
    private Producto yerba;  // no controla: se compra a pedido

    @BeforeEach
    void setUp() {
        negocio = crearNegocio();
        admin = crearUsuario(negocio);
        Subcategoria sub = crearSubcategoria("Almacén");
        coca = crearProducto("Coca", 1000, 600.0, 4, sub);
        yerba = crearProducto("Yerba", 5000, 4000.0, 0, sub);
        jdbc.update("UPDATE productos SET controlar_stock = false WHERE id = ?", yerba.getId());
    }

    @Test
    void muestraSoloLosOnlineQueHayQueEntregar() throws Exception {
        Long pagado = pedido(EstadoPedido.PAGADO, MetodoPago.MERCADO_PAGO, null, Map.of(coca, 1));
        Long transferencia = pedido(EstadoPedido.PENDIENTE, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 1));
        pedido(EstadoPedido.PENDIENTE, MetodoPago.MERCADO_PAGO, null, Map.of(coca, 1));
        pedido(EstadoPedido.PAGADO, MetodoPago.EFECTIVO, 1L, Map.of(coca, 1)); // mostrador
        pedido(EstadoPedido.ENTREGADO, MetodoPago.EFECTIVO, null, Map.of(coca, 1));
        pedido(EstadoPedido.CANCELADO, MetodoPago.EFECTIVO, null, Map.of(coca, 1));

        JsonNode r = ver();
        assertEquals(2, r.get("pedidos").size());
        assertEquals(pagado, r.at("/pedidos/0/id").asLong());
        assertEquals(transferencia, r.at("/pedidos/1/id").asLong());

        // Otra tienda no los ve ni los puede tocar
        Long item = r.at("/pedidos/0/items/0/id").asLong();
        admin = crearUsuario(crearNegocio());
        assertEquals(0, ver().get("pedidos").size());
        cambiar(pagado, item, Map.of("preparada", 1)).andExpect(status().isConflict());
    }

    @Test
    void enElLocal_noDejaPasarseDeLaCantidad_yQuedaListo() throws Exception {
        Long id = pedido(EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 2));
        Long item = ver().at("/pedidos/0/items/0/id").asLong();

        cambiar(id, item, Map.of("preparada", 3)).andExpect(status().isConflict());
        enviar(post("/api/picking/pedidos/" + id + "/cerrar"), Map.of()).andExpect(status().isConflict()); // nada juntado
        cambiar(id, item, Map.of("preparada", 2)).andExpect(status().isNoContent());
        enviar(post("/api/picking/pedidos/" + id + "/cerrar"), Map.of()).andExpect(status().isNoContent());

        JsonNode p = ver().at("/pedidos/0");
        assertFalse(p.get("preparadoEn").isNull());
        assertTrue(p.get("faltantes").isNull());
        cambiar(id, item, Map.of("preparada", 1)).andExpect(status().isConflict()); // ya está listo
        assertEquals(4, stock(coca)); // preparar no toca el stock: lo hace la venta
    }

    @Test
    void conFaltantes_bajaElTotalSiNoEstaPago_yAvisaCuantoDevolverSiEstaPago() throws Exception {
        Long pendiente = pedido(EstadoPedido.PENDIENTE, MetodoPago.EFECTIVO, null, Map.of(coca, 3));
        Long pagado = pedido(EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 3));
        for (JsonNode p : ver().get("pedidos")) {
            cambiar(p.get("id").asLong(), p.at("/items/0/id").asLong(), Map.of("preparada", 1)).andExpect(status().isNoContent());
            enviar(post("/api/picking/pedidos/" + p.get("id").asLong() + "/cerrar"), Map.of()).andExpect(status().isNoContent());
        }

        JsonNode r = ver();
        assertEquals("2 x Coca", r.at("/pedidos/0/faltantes").asText());
        assertEquals(1000, r.at("/pedidos/0/total").asDouble());
        assertTrue(r.at("/pedidos/0/montoFaltante").isNull());
        assertEquals(3000, r.at("/pedidos/1/total").asDouble());
        assertEquals(2000, r.at("/pedidos/1/montoFaltante").asDouble());

        enviar(post("/api/picking/pedidos/" + pagado + "/reabrir"), Map.of()).andExpect(status().isNoContent());
        assertTrue(ver().at("/pedidos/1/preparadoEn").isNull());
        assertNotNull(pendiente);
    }

    @Test
    void laCompra_seReparteEntrePedidos_yActualizaCostosYStock() throws Exception {
        Long primero = pedido(EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 2));
        Long segundo = pedido(EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 3, yerba, 1));
        cambiar(primero, item(primero, coca), Map.of("preparada", 1)).andExpect(status().isNoContent()); // 1 estaba en el local
        enviar(post("/api/picking/mayorista"), Map.of("pedidoIds", List.of(segundo, primero))).andExpect(status().isNoContent());

        // Hacen falta 1 + 3 Cocas. Se compran 3: alcanza para el primero y queda 1 pendiente en el segundo
        comprar(coca, 3, null).andExpect(status().isNoContent());
        enviar(post("/api/picking/compra/terminar"), Map.of()).andExpect(status().isConflict()); // sin costo
        comprar(coca, 3, 800.0).andExpect(status().isNoContent());
        comprar(yerba, 2, 3500.0).andExpect(status().isNoContent());

        JsonNode r = leer(enviar(post("/api/picking/compra/terminar"), Map.of()).andExpect(status().isOk()));
        assertEquals(9400, r.get("total").asDouble());
        assertEquals(primero, r.at("/pedidos/0/id").asLong());
        assertTrue(r.at("/pedidos/0/completo").asBoolean());
        assertFalse(r.at("/pedidos/1/completo").asBoolean());
        assertEquals("Yerba", r.at("/sobrantes/0/nombre").asText());
        assertEquals(1, r.at("/sobrantes/0/cantidad").asInt());

        assertEquals(700.0, costoVenta(primero, coca)); // una a 600 y otra a 800
        assertEquals(800.0, costoVenta(segundo, coca));
        assertEquals(3500.0, costoVenta(segundo, yerba));
        assertEquals(7, stock(coca));
        assertEquals(685.71, ppp(coca)); // (4 x 600 + 3 x 800) / 7
        assertEquals(3500.0, ppp(yerba));

        // Repetir "Terminar" no vuelve a sumar nada, y lo que faltó sigue en la lista
        enviar(post("/api/picking/compra/terminar"), Map.of()).andExpect(status().isConflict());
        assertEquals(7, stock(coca));
        JsonNode p = ver().at("/pedidos/1");
        assertTrue(p.get("preparadoEn").isNull());
        assertEquals(1, p.get("items").findValues("preparada").stream().filter(n -> n.asInt() == 2).count());
    }

    @Test
    void siCambiaElPedido_hayQueVolverAPrepararlo_yElCarritoNoDuplica() throws Exception {
        Long id = pedido(EstadoPedido.PENDIENTE, MetodoPago.EFECTIVO, null, Map.of(coca, 1));
        cambiar(id, item(id, coca), Map.of("preparada", 1)).andExpect(status().isNoContent());
        enviar(post("/api/picking/pedidos/" + id + "/cerrar"), Map.of()).andExpect(status().isNoContent());
        enviar(post("/api/pedidos/" + id + "/items?productoId=" + yerba.getId() + "&cantidad=1"), Map.of()).andExpect(status().isOk());
        assertTrue(ver().at("/pedidos/0/preparadoEn").isNull());

        comprar(yerba, 1, null).andExpect(status().isNoContent());
        comprar(yerba, 2, 10.0).andExpect(status().isNoContent());
        assertEquals(1, ver().get("compra").size());
        comprar(yerba, 0, null).andExpect(status().isNoContent());
        assertEquals(0, ver().get("compra").size());
        comprar(yerba, 1, -5.0).andExpect(status().isConflict());
    }

    @Test
    void enMiLocal_noPideCosto_niTocaStockNiCostos() throws Exception {
        Long id = pedido(EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 2));
        enviar(post("/api/picking/mayorista"), Map.of("pedidoIds", List.of(id))).andExpect(status().isNoContent());
        comprar(coca, 3, null).andExpect(status().isNoContent());

        JsonNode r = leer(enviar(post("/api/picking/compra/terminar?enMiLocal=true"), Map.of()).andExpect(status().isOk()));
        assertTrue(r.at("/pedidos/0/completo").asBoolean());
        assertEquals(1, r.at("/sobrantes/0/cantidad").asInt());
        assertEquals(4, stock(coca));
        assertEquals(600.0, ppp(coca));
        assertEquals(600.0, costoVenta(id, coca));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE producto_id = ?", Integer.class, coca.getId()));
    }

    @Test
    void cancelarLaPreparacion_dejaElPedidoComoNuevo() throws Exception {
        Long id = pedido(EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 2));
        cambiar(id, item(id, coca), Map.of("preparada", 1, "enMayorista", true)).andExpect(status().isNoContent());
        enviar(post("/api/picking/pedidos/" + id + "/cancelar"), Map.of()).andExpect(status().isNoContent());

        JsonNode p = ver().at("/pedidos/0");
        assertEquals("PAGADO", p.get("estado").asText());
        assertEquals(0, p.at("/items/0/preparada").asInt());
        assertEquals(2, p.at("/items/0/cantidad").asInt());
        assertFalse(p.at("/items/0/enMayorista").asBoolean());
    }

    @Test
    void reemplazarEnUnPedidoPago_ajustaStockYDiferencia_ySePuedeDeshacer() throws Exception {
        Producto otra = crearProducto("Pepsi", 1200, 700.0, 10, coca.getSubcategoria());
        Long id = pedido(EstadoPedido.PAGADO, MetodoPago.TRANSFERENCIA, null, Map.of(coca, 3));
        Long original = item(id, coca);
        cambiar(id, original, Map.of("preparada", 1)).andExpect(status().isNoContent());

        reemplazar(id, original, otra, 3, false).andExpect(status().isConflict()); // una ya está juntada
        reemplazar(id, original, coca, 1, false).andExpect(status().isConflict());
        reemplazar(id, original, otra, 2, false).andExpect(status().isNoContent());

        JsonNode p = ver().at("/pedidos/0");
        assertEquals(2, p.get("items").size());
        assertEquals(1, p.at("/items/0/cantidad").asInt());
        assertEquals("Coca", p.at("/items/1/reemplazaA").asText());
        assertEquals(3400, p.get("total").asDouble());
        assertEquals(400, p.get("ajusteCobro").asDouble());
        assertEquals(6, stock(coca)); // vuelven las 2 que se habían descontado al cobrar
        assertEquals(8, stock(otra));
        assertEquals(700.0, costoVenta(id, otra));

        enviar(post("/api/picking/pedidos/" + id + "/items/" + item(id, otra) + "/deshacer"), Map.of()).andExpect(status().isNoContent());
        p = ver().at("/pedidos/0");
        assertEquals(1, p.get("items").size());
        assertEquals(3, p.at("/items/0/cantidad").asInt());
        assertEquals(1, p.at("/items/0/preparada").asInt());
        assertEquals(3000, p.get("total").asDouble());
        assertEquals(0, p.get("ajusteCobro").asDouble());
        assertEquals(4, stock(coca));
        assertEquals(10, stock(otra));
        enviar(post("/api/picking/pedidos/" + id + "/items/" + original + "/deshacer"), Map.of()).andExpect(status().isConflict());
    }

    @Test
    void enUnPedidoSinPagar_cambiaSoloElTotal_yElReemplazoSigueEnLaLista() throws Exception {
        Producto otra = crearProducto("Pepsi", 1200, 700.0, 10, coca.getSubcategoria());
        Long id = pedido(EstadoPedido.PENDIENTE, MetodoPago.EFECTIVO, null, Map.of(coca, 2));
        enviar(post("/api/picking/mayorista"), Map.of("pedidoIds", List.of(id))).andExpect(status().isNoContent());

        reemplazar(id, item(id, coca), otra, 2, true).andExpect(status().isNoContent());
        JsonNode p = ver().at("/pedidos/0");
        assertEquals(1, p.get("items").size());
        assertEquals(2000, p.get("total").asDouble()); // se cobra lo mismo
        assertTrue(p.at("/items/0/enMayorista").asBoolean());

        enviar(post("/api/picking/pedidos/" + id + "/items"), Map.of("productoId", yerba.getId(), "cantidad", 1)).andExpect(status().isNoContent());
        p = ver().at("/pedidos/0");
        assertEquals(7000, p.get("total").asDouble());
        assertTrue(p.at("/items/1/agregado").asBoolean());
        assertTrue(p.get("ajusteCobro").isNull());
        assertEquals(10, stock(otra));

        enviar(post("/api/picking/pedidos/" + id + "/items/" + item(id, yerba) + "/deshacer"), Map.of()).andExpect(status().isNoContent());
        assertEquals(2000, ver().at("/pedidos/0/total").asDouble());

        // No se puede meter un producto de otra tienda
        negocio = crearNegocio();
        Producto ajeno = crearProducto("Ajeno", 100, 50.0, 1, crearSubcategoria("X"));
        reemplazar(id, item(id, otra), ajeno, 1, false).andExpect(status().isConflict());
    }

    // ---------- Ayudas ----------

    private ResultActions reemplazar(Long pedidoId, Long itemId, Producto por, int cantidad, boolean mismoPrecio) throws Exception {
        return enviar(post("/api/picking/pedidos/" + pedidoId + "/items/" + itemId + "/reemplazar"),
                Map.of("productoId", por.getId(), "cantidad", cantidad, "mismoPrecio", mismoPrecio));
    }


    private JsonNode ver() throws Exception {
        return leer(mvc.perform(conToken(get("/api/picking"))).andExpect(status().isOk()));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder b) {
        return b.header("Authorization", "Bearer " + JwtUtil.generateToken(admin)).accept(MediaType.APPLICATION_JSON);
    }

    private ResultActions enviar(MockHttpServletRequestBuilder b, Object cuerpo) throws Exception {
        return mvc.perform(conToken(b).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private ResultActions cambiar(Long pedidoId, Long itemId, Map<String, Object> cambio) throws Exception {
        return enviar(put("/api/picking/pedidos/" + pedidoId + "/items/" + itemId), cambio);
    }

    private ResultActions comprar(Producto p, int cantidad, Double costo) throws Exception {
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("cantidad", cantidad);
        cuerpo.put("costo", costo);
        return enviar(put("/api/picking/compra/" + p.getId()), cuerpo);
    }

    private Long item(Long pedidoId, Producto p) {
        return jdbc.queryForObject("SELECT id FROM detalle_pedidos WHERE pedido_id = ? AND producto_id = ?", Long.class, pedidoId, p.getId());
    }

    private Double costoVenta(Long pedidoId, Producto p) {
        return jdbc.queryForObject("SELECT costo_unitario FROM detalle_pedidos WHERE pedido_id = ? AND producto_id = ?", Double.class, pedidoId, p.getId());
    }

    private Integer stock(Producto p) {
        return jdbc.queryForObject("SELECT stock FROM productos WHERE id = ?", Integer.class, p.getId());
    }

    private Double ppp(Producto p) {
        return jdbc.queryForObject("SELECT ppp FROM productos WHERE id = ?", Double.class, p.getId());
    }

    private Long pedido(EstadoPedido estado, MetodoPago metodo, Long cajaId, Map<Producto, Integer> contenido) {
        Pedido p = new Pedido();
        p.setNegocio(negocio);
        p.setUsuario(admin);
        p.setEstado(estado);
        p.setMetodoPago(metodo);
        p.setCajaId(cajaId);
        double total = 0;
        for (Map.Entry<Producto, Integer> e : contenido.entrySet()) {
            DetallePedido d = new DetallePedido();
            d.setProducto(e.getKey());
            d.setCantidad(e.getValue());
            d.setPrecioUnitario(e.getKey().getPrecio());
            d.setNegocio(negocio);
            d.guardarCosto();
            p.addDetalle(d);
            total += e.getValue() * e.getKey().getPrecio();
        }
        p.setTotal(total);
        return pedidos.save(p).getId();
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
