package lumato.desarrolo.tiendavirtual.controller;

import lumato.desarrolo.tiendavirtual.dto.*;
import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.service.ProductoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;


@RestController
@RequestMapping("/api/productos")
@CrossOrigin(origins = "*") // Permite que tu frontend HTML/JS se conecte sin bloqueos de seguridad CORS
public class ProductoController {

    @Autowired
    private ProductoService productoService;

    // Dominio base del SaaS: cada tienda vive en <slug>.<baseDomain>
    @Value("${app.base.domain:lumatosystem.com.ar}")
    private String baseDomain;

    @GetMapping
    public ResponseEntity<Page<Producto>> obtenerProductos(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "false") boolean todos,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) Long subcategoriaId,
            @RequestParam(required = false) Integer stockMax) {

        Page<Producto> productos = productoService.obtenerProductosPaginadosYFiltrados(page, size, todos, busqueda, categoriaId, subcategoriaId, stockMax);
        return ResponseEntity.ok(productos);
    }

    // Endpoint: GET /api/productos/id
    @GetMapping("/{id}")
    public Producto buscarProducto(@PathVariable Long id) {
       return productoService.obtenerPorId(id);
    }

    @GetMapping("/ofertas")
    public ResponseEntity<Page<Producto>> verOfertas(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        Page<Producto> ofertasPaginadas = productoService.obtenerOfertas(page, size);
        return ResponseEntity.ok(ofertasPaginadas);
    }

    // Endpoint admin: PUT /api/productos/id/estado
    @PutMapping("/{id}/estado")
    public ResponseEntity<String> cambiarEstado(@PathVariable Long id, @RequestParam Boolean disponible) {

        Producto producto = productoService.obtenerPorId(id);

        producto.setDisponible(disponible);

        productoService.guardarProducto(producto);

        return ResponseEntity.ok("Estado actualizado correctamente");
    }

    // Endpoint Admin: POST /api/productos
    @PostMapping
    public ResponseEntity<String> crearProducto(@RequestBody Producto producto) {
        productoService.guardarProducto(producto);
        return ResponseEntity.ok("Producto guardado correctamente");
    }

    // Endpoint Admin: DELETE /api/productos/{id}
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> borrarProducto(@PathVariable Long id) {
        productoService.eliminarProducto(id);
        return ResponseEntity.noContent().build(); // Devuelve un 204 No Content (éxito al borrar)
    }

    // Endpoint Admin/Caja: GET /api/productos/codigo/{codigoBarra}
    @GetMapping("/codigo/{codigoBarra}")
    public ResponseEntity<Producto> buscarProductoPorCodigo(
            @PathVariable String codigoBarra,
            @RequestHeader("Authorization") String authHeader) {

        // 2. Limpiamos el código
        String codigoLimpio = codigoBarra.trim();

        try {
            // 3. Delegamos al servicio pasando el Token (para aislar por negocio)
            Producto producto = productoService.buscarPorCodigoBarraSaaS(codigoLimpio, authHeader);
            return ResponseEntity.ok(producto);

        } catch (RuntimeException e) {
            // Si no existe o es de otro local, devolvemos 404
            return ResponseEntity.notFound().build();
        }
    }
    //Modoficar Producto
    @PutMapping("/{id}")
    public void modificarProducto(@PathVariable Long id,
                               @RequestBody Producto productoModificado) {
        productoService.modificarProducto(id, productoModificado);
    }


    // Endpoint Admin: PUT /api/productos/{id}/stock
    @PutMapping("/{id}/stock")
    public ResponseEntity<Producto> ingresarStock(
            @PathVariable Long id,
            @RequestBody IngresoUnidadStockDTO ingreso,
            @RequestHeader("Authorization") String authHeader) {

        try {
            Producto productoActualizado = productoService.ingresarStock(
                    id,
                    ingreso.getCantidad(),
                    ingreso.getPrecioCompra(),
                    authHeader
            );
            return ResponseEntity.ok(productoActualizado);
        } catch (RuntimeException e) {
            // Manejo de errores más limpio
            return ResponseEntity.notFound().build();
        }
    }

    private LocalDateTime toUtcLocalDateTime(Instant instant) {
        return instant != null ? LocalDateTime.ofInstant(instant, ZoneOffset.UTC) : null;
    }

    // Endpoint Admin: PUT /api/productos/categoria/{categoriaId}/oferta
    @PutMapping("/categoria/{categoriaId}/oferta")
    public ResponseEntity<String> aplicarOfertaPorCategoria(
            @PathVariable Long categoriaId,
            @RequestBody OfertaDTO ofertaDTO) {

        if (ofertaDTO.getPorcentaje() == null) {
            return ResponseEntity.badRequest().body("Las ofertas masivas solo aceptan porcentaje.");
        }

        productoService.aplicarOfertaMasiva(categoriaId, ofertaDTO.getPorcentaje(), toUtcLocalDateTime(ofertaDTO.getFechaFinOferta()));

        return ResponseEntity.ok("Oferta masiva aplicada correctamente");
    }


    // Endpoint Admin: PUT /api/productos/{id}/oferta
    @PutMapping("/{id}/oferta")
    public ResponseEntity<Producto> aplicarOferta(
            @PathVariable Long id,
            @RequestBody OfertaDTO ofertaDTO) {

        Producto producto = productoService.aplicarOferta(
                id,
                ofertaDTO.getPorcentaje(),
                ofertaDTO.getPrecioFijo(),
                toUtcLocalDateTime(ofertaDTO.getFechaFinOferta())
        );

        if (producto != null) {
            return ResponseEntity.ok(producto);
        }
        return ResponseEntity.notFound().build();
    }

    // Endpoint Admin: DELETE /api/productos/{id}/oferta
    @DeleteMapping("/{id}/oferta")
    public ResponseEntity<Producto> quitarOferta(@PathVariable Long id) {
        Producto producto = productoService.quitarOferta(id);

        if (producto != null) {
            return ResponseEntity.ok(producto);
        }
        return ResponseEntity.notFound().build();
    }

    // Endpoint Admin: DELETE /api/productos/ofertas/todas
    @DeleteMapping("/ofertas/todas")
    public ResponseEntity<?> quitarTodasLasOfertas() {
        int afectadas = productoService.quitarTodasLasOfertas();
        return ResponseEntity.ok(java.util.Map.of("mensaje", "Se quitaron todas las ofertas", "cantidad", afectadas));
    }

    // Endpoint Admin: POST /api/productos/ofertas/quitar-lote
    @PostMapping("/ofertas/quitar-lote")
    public ResponseEntity<?> quitarOfertasEnLote(@RequestBody List<Long> ids) {
        int afectadas = productoService.quitarOfertasSeleccionadas(ids);
        return ResponseEntity.ok(Map.of("mensaje", "Se quitaron las ofertas seleccionadas", "cantidad", afectadas));
    }

    @GetMapping("/ofertas/cantidad")
    public long cantProductosOferta(){
        return productoService.contProductosOferta();
    }
    // Endpoint: GET /api/productos/estadisticas
    @GetMapping("/estadisticas")
    public ResponseEntity<ProductoStatsDTO> obtenerEstadisticasInventario() {
        return ResponseEntity.ok(productoService.obtenerEstadisticasInventario());
    }

    // GET: /api/productos/sugerencia/{codigoBarras}
    @GetMapping("/sugerencia/{codigoBarras}")
    public ResponseEntity<ProductoSugeridoDTO> obtenerSugerenciaDeRed(@PathVariable String codigoBarras) {
        try {
            ProductoSugeridoDTO sugerencia = productoService.buscarSugerenciaGlobal(codigoBarras);

            if (sugerencia != null) {
                return ResponseEntity.ok(sugerencia);
            } else {
                return ResponseEntity.noContent().build(); // Devuelve 204 si no hay sugerencias
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    // =========================================================================
    // ENDPOINT PÚBLICO E-COMMERCE (SaaS) - NO REQUIERE TOKEN
    // =========================================================================

    @GetMapping("/publico/ofertas")
    public ResponseEntity<?> obtenerOfertasPublicas(
            @RequestParam String tiendaSlug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        try {
            // 1. Traemos las entidades originales de la BD
            Page<Producto> ofertas = productoService.obtenerOfertasPorTiendaSlug(tiendaSlug, page, size);

            // 2. Las pasamos por el filtro del DTO
            Page<ProductoPublicoDTO> ofertasSeguras = ofertas.map(p -> new ProductoPublicoDTO(
                    p.getId(),
                    p.getNombre(),
                    p.getDescripcion(),
                    p.getPrecio(),
                    p.getEsOferta(),
                    p.getPrecioOferta(),
                    p.getFechaFinOferta(),
                    p.getImagenUrl(),
                    p.getCodigoBarra(),
                    p.getStock()
            ));

            // 3. Devolvemos la lista limpia y sin costos
            return ResponseEntity.ok(ofertasSeguras);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }
    @GetMapping("/publico")
    public ResponseEntity<?> obtenerCatalogoPublico(
            @RequestParam String tiendaSlug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) Long subcategoriaId) {
        try {
            Page<Producto> catalogo = productoService.obtenerCatalogoPorTiendaSlug(
                    tiendaSlug, page, size, busqueda, categoriaId, subcategoriaId);

            Page<ProductoPublicoDTO> catalogoSeguro = catalogo.map(p -> new ProductoPublicoDTO(
                    p.getId(),
                    p.getNombre(),
                    p.getDescripcion(),
                    p.getPrecio(),
                    p.getEsOferta(),
                    p.getPrecioOferta(),
                    p.getFechaFinOferta(),
                    p.getImagenUrl(),
                    p.getCodigoBarra(),
                    p.getStock()
            ));

            return ResponseEntity.ok(catalogoSeguro);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/publico/{id}")
    public ResponseEntity<?> obtenerProductoPublicoPorId(
            @PathVariable Long id,
            @RequestParam String tiendaSlug) {
        try {
            Producto p = productoService.obtenerProductoPublico(id, tiendaSlug);


            ProductoPublicoDTO dtoSeguro = new ProductoPublicoDTO(
                    p.getId(),
                    p.getNombre(),
                    p.getDescripcion(),
                    p.getPrecio(),
                    p.getEsOferta(),
                    p.getPrecioOferta(),
                    p.getFechaFinOferta(),
                    p.getImagenUrl(),
                    p.getCodigoBarra(),
                    p.getStock()
            );

            return ResponseEntity.ok(dtoSeguro);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    /**
     * Endpoint público que devuelve metadatos Open Graph (og:image, og:title, og:description)
     * para previsualizaciones enriquecidas en WhatsApp, Estados y redes sociales,
     * y redirige inmediatamente por JS al producto en el storefront React.
     */
    @GetMapping(value = "/publico/compartir/{id}", produces = "text/html; charset=UTF-8")
    public ResponseEntity<String> compartirProductoConVistaPrevia(
            @PathVariable Long id,
            @RequestParam(defaultValue = "smisanperfumeria") String tiendaSlug,
            @RequestParam(required = false) String redirect) {
        try {
            Producto p = productoService.obtenerProductoPublico(id, tiendaSlug);
            String slugSeguro = tiendaSlug.replaceAll("[^a-zA-Z0-9_-]", "");
            String urlDestinoPorDefecto = "https://" + slugSeguro + "." + baseDomain + "/producto/" + id;
            String urlProductoFrontend = validarUrlDestino(redirect, urlDestinoPorDefecto);

            boolean ofertaVigente = Boolean.TRUE.equals(p.getEsOferta())
                    && p.getPrecioOferta() != null
                    && (p.getFechaFinOferta() == null || p.getFechaFinOferta().isAfter(LocalDateTime.now(ZoneOffset.UTC)));

            double precioFinal = ofertaVigente ? p.getPrecioOferta() : (p.getPrecio() != null ? p.getPrecio() : 0.0);
            double precioBase = p.getPrecio() != null ? p.getPrecio() : 0.0;

            NumberFormat nf = NumberFormat.getNumberInstance(new Locale("es", "AR"));
            nf.setMaximumFractionDigits(2);
            String precioFormateado = "$" + nf.format(precioFinal);

            String nombreTienda = (p.getNegocio() != null && p.getNegocio().getNombre() != null)
                    ? p.getNegocio().getNombre()
                    : "Tienda Online";

            StringBuilder tituloOg = new StringBuilder();
            tituloOg.append(p.getNombre()).append(" - ").append(precioFormateado);
            if (ofertaVigente && precioBase > precioFinal && precioBase > 0) {
                long descuento = Math.round(((precioBase - precioFinal) / precioBase) * 100.0);
                if (descuento > 0) {
                    tituloOg.append(" (").append(descuento).append("% OFF)");
                }
            }

            String descBase = (p.getDescripcion() != null && !p.getDescripcion().isBlank())
                    ? p.getDescripcion().trim().replaceAll("\\s+", " ")
                    : "Disponible en " + nombreTienda;
            if (descBase.length() > 140) {
                descBase = descBase.substring(0, 137) + "...";
            }

            StringBuilder descripcionOg = new StringBuilder();
            descripcionOg.append(p.getNombre()).append(" · Precio: ").append(precioFormateado);
            if (ofertaVigente && precioBase > precioFinal) {
                descripcionOg.append(" (Antes $").append(nf.format(precioBase)).append(")");
            }
            descripcionOg.append(" — ").append(descBase);

            String imagenOg = "";
            if (esUrlHttpValida(p.getImagenUrl())) {
                imagenOg = p.getImagenUrl();
            } else if (p.getNegocio() != null && esUrlHttpValida(p.getNegocio().getLogoUrl())) {
                imagenOg = p.getNegocio().getLogoUrl();
            }

            String safeTitle = HtmlUtils.htmlEscape(tituloOg.toString());
            String safeDesc = HtmlUtils.htmlEscape(descripcionOg.toString());
            String safeSite = HtmlUtils.htmlEscape(nombreTienda);
            String safeUrl = HtmlUtils.htmlEscape(urlProductoFrontend);
            String safeImg = HtmlUtils.htmlEscape(imagenOg);
            String safeProdName = HtmlUtils.htmlEscape(p.getNombre());
            String safePrecio = HtmlUtils.htmlEscape(precioFormateado);
            String safeJsUrl = urlProductoFrontend.replace("\\", "\\\\").replace("\"", "\\\"");

            String metaImageBlock = !safeImg.isEmpty()
                    ? "  <meta property=\"og:image\" content=\"" + safeImg + "\" />\n"
                    + "  <meta property=\"og:image:alt\" content=\"" + safeProdName + "\" />\n"
                    + "  <meta name=\"twitter:image\" content=\"" + safeImg + "\" />\n"
                    : "";

            String html = "<!doctype html>\n"
                    + "<html lang=\"es\">\n"
                    + "<head>\n"
                    + "  <meta charset=\"UTF-8\" />\n"
                    + "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />\n"
                    + "  <title>" + safeTitle + " | " + safeSite + "</title>\n"
                    + "  <meta name=\"description\" content=\"" + safeDesc + "\" />\n"
                    + "  <meta property=\"og:type\" content=\"product\" />\n"
                    + "  <meta property=\"og:site_name\" content=\"" + safeSite + "\" />\n"
                    + "  <meta property=\"og:title\" content=\"" + safeTitle + "\" />\n"
                    + "  <meta property=\"og:description\" content=\"" + safeDesc + "\" />\n"
                    + "  <meta property=\"og:url\" content=\"" + safeUrl + "\" />\n"
                    + "  <meta property=\"product:price:amount\" content=\"" + precioFinal + "\" />\n"
                    + "  <meta property=\"product:price:currency\" content=\"ARS\" />\n"
                    + metaImageBlock
                    + "  <meta name=\"twitter:card\" content=\"summary_large_image\" />\n"
                    + "  <meta name=\"twitter:title\" content=\"" + safeTitle + "\" />\n"
                    + "  <meta name=\"twitter:description\" content=\"" + safeDesc + "\" />\n"
                    + "  <script>window.location.replace(\"" + safeJsUrl + "\");</script>\n"
                    + "</head>\n"
                    + "<body style=\"font-family:system-ui,-apple-system,sans-serif;background:#f8fafc;color:#0f172a;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px;\">\n"
                    + "  <div style=\"max-width:420px;width:100%;background:#fff;border-radius:20px;padding:24px;text-align:center;box-shadow:0 10px 30px rgba(0,0,0,.08);\">\n"
                    + (!safeImg.isEmpty() ? "    <img src=\"" + safeImg + "\" alt=\"" + safeProdName + "\" style=\"width:100%;max-height:260px;object-fit:cover;border-radius:14px;margin-bottom:16px;\" />\n" : "")
                    + "    <h1 style=\"font-size:20px;margin:0 0 8px;\">" + safeProdName + "</h1>\n"
                    + "    <p style=\"font-size:24px;font-weight:800;color:#0d9488;margin:0 0 12px;\">" + safePrecio + "</p>\n"
                    + "    <p style=\"font-size:14px;color:#475569;margin:0 0 20px;\">" + safeDesc + "</p>\n"
                    + "    <a href=\"" + safeUrl + "\" style=\"display:inline-block;background:#0d9488;color:#fff;text-decoration:none;font-weight:700;padding:12px 24px;border-radius:12px;\">Ver producto en " + safeSite + "</a>\n"
                    + "  </div>\n"
                    + "</body>\n"
                    + "</html>";

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("text/html; charset=UTF-8"))
                    .body(html);
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.parseMediaType("text/html; charset=UTF-8"))
                    .body("<!doctype html><html lang=\"es\"><head><meta charset=\"UTF-8\"><title>Producto no disponible</title></head><body><p>El producto solicitado no está disponible.</p></body></html>");
        }
    }

    private boolean esUrlHttpValida(String url) {
        return url != null && (url.startsWith("https://") || url.startsWith("http://"));
    }

    private String validarUrlDestino(String redirect, String fallback) {
        if (redirect == null || redirect.isBlank()) {
            return fallback;
        }
        try {
            URI uri = URI.create(redirect.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return fallback;
            boolean esquemaValido = "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
            String hostLower = host.toLowerCase();
            String dominio = baseDomain.toLowerCase();
            boolean hostValido = hostLower.equals("localhost")
                    || hostLower.endsWith(".localhost")
                    || hostLower.equals(dominio)
                    || hostLower.endsWith("." + dominio);
            return (esquemaValido && hostValido) ? uri.toString() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    }
