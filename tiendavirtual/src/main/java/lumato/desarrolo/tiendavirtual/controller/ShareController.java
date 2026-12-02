package lumato.desarrolo.tiendavirtual.controller;

import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.service.ProductoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

@RestController
@RequestMapping("/share")
public class ShareController {

    private final ProductoService productoService;
    private final String frontendBaseUrl;
    private final String defaultSlug;

    public ShareController(
            ProductoService productoService,
            @Value("${app.frontend-url:https://smisanperfumeria.onrender.com}") String frontendBaseUrl,
            @Value("${app.default-slug:smisanperfumeria}") String defaultSlug
    ) {
        this.productoService = productoService;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
        this.defaultSlug = defaultSlug;
    }

    // Ruta directa para el dominio principal: /share/producto/3
    @GetMapping(value = "/producto/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> compartirProductoDirecto(@PathVariable Long id) {
        return construirRespuestaShare(defaultSlug, id, true);
    }

    // Ruta multi-tenant por slug: /share/{slug}/producto/3
    @GetMapping(value = "/{slug}/producto/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> compartirProductoConSlug(
            @PathVariable String slug,
            @PathVariable Long id
    ) {
        return construirRespuestaShare(slug, id, false);
    }

    private ResponseEntity<String> construirRespuestaShare(String slug, Long id, boolean esRutaDirecta) {
        try {
            Producto producto = productoService.obtenerProductoPublico(id, slug);

            String slugCanonico = (producto.getNegocio() != null && producto.getNegocio().getSlug() != null)
                    ? producto.getNegocio().getSlug()
                    : slug;

            Double precioFinal = (Boolean.TRUE.equals(producto.getEsOferta()) && producto.getPrecioOferta() != null)
                    ? producto.getPrecioOferta()
                    : producto.getPrecio();

            String precioTexto = (precioFinal != null) ? " - $" + precioFinal : "";
            String tituloRaw = producto.getNombre() + precioTexto;
            String descripcionRaw = (producto.getDescripcion() != null && !producto.getDescripcion().isBlank())
                    ? producto.getDescripcion()
                    : "Consultá disponibilidad y detalles en " + slugCanonico;

            String titulo = HtmlUtils.htmlEscape(tituloRaw);
            String descripcion = HtmlUtils.htmlEscape(descripcionRaw);

            // Fallback a logo del negocio si el producto no tiene foto
            String imagenUrl;
            if (producto.getImagenUrl() != null && !producto.getImagenUrl().isBlank()) {
                imagenUrl = producto.getImagenUrl();
            } else if (producto.getNegocio() != null && producto.getNegocio().getLogoUrl() != null
                    && !producto.getNegocio().getLogoUrl().isBlank()) {
                imagenUrl = producto.getNegocio().getLogoUrl();
            } else {
                imagenUrl = frontendBaseUrl + "/logo-default.png";
            }

            // Si entró por /share/producto/3 lo mandamos a /producto/3; si entró por slug, a /tienda/{slug}?productoId={id}
            String destinoFrontend = esRutaDirecta
                    ? frontendBaseUrl + "/producto/" + id
                    : frontendBaseUrl + "/tienda/" + slugCanonico + "?productoId=" + id;

            String html = """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <title>%s</title>

                    <!-- Open Graph (WhatsApp, Facebook, Instagram) -->
                    <meta property="og:type" content="product" />
                    <meta property="og:title" content="%s" />
                    <meta property="og:description" content="%s" />
                    <meta property="og:image" content="%s" />
                    <meta property="og:url" content="%s" />

                    <!-- Twitter / X -->
                    <meta name="twitter:card" content="summary_large_image" />
                    <meta name="twitter:title" content="%s" />
                    <meta name="twitter:description" content="%s" />
                    <meta name="twitter:image" content="%s" />

                    <!-- Redirección automática al frontend -->
                    <meta http-equiv="refresh" content="0;url=%s" />
                    <script>window.location.replace("%s");</script>
                </head>
                <body>
                    <p>Redirigiendo al producto...</p>
                </body>
                </html>
                """.formatted(
                    titulo,
                    titulo, descripcion, HtmlUtils.htmlEscape(imagenUrl), HtmlUtils.htmlEscape(destinoFrontend),
                    titulo, descripcion, HtmlUtils.htmlEscape(imagenUrl),
                    destinoFrontend, destinoFrontend
            );

            return ResponseEntity.ok(html);

        } catch (RuntimeException ex) {
            String mensajeError = HtmlUtils.htmlEscape(
                    "CATALOGO_INACTIVO".equals(ex.getMessage())
                            ? "Este catálogo no está disponible en este momento."
                            : "Producto no encontrado."
            );
            String fallbackHtml = """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <title>%s</title>
                    <meta property="og:title" content="%s" />
                </head>
                <body>
                    <p>%s</p>
                </body>
                </html>
                """.formatted(mensajeError, mensajeError, mensajeError);

            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(fallbackHtml);
        }
    }
}