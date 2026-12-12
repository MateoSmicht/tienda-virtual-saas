package lumato.desarrolo.tiendavirtual.controller;

import lumato.desarrolo.tiendavirtual.repository.NegocioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/negocios")
public class NegocioController {

    @Autowired
    private NegocioRepository negocioRepository;

    @GetMapping("/publico/datos")
    public ResponseEntity<?> obtenerDatosPublicosTienda(@RequestParam String tiendaSlug) {
        return negocioRepository.findBySlug(tiendaSlug)
                .map(negocio -> {
                    if (negocio.getEcommerceHabilitado() == null || !negocio.getEcommerceHabilitado()) {
                        return ResponseEntity.badRequest().body(java.util.Map.of("error", "CATALOGO_INACTIVO"));
                    }

                    boolean mpHabilitado = (negocio.getMpAccessToken() != null && !negocio.getMpAccessToken().trim().isEmpty());

                    // Solo se publica si tiene formato de ID de GA4, para no inyectar cualquier cosa en la página
                    String gaId = negocio.getGoogleAnalyticsId() != null ? negocio.getGoogleAnalyticsId().trim().toUpperCase() : "";
                    if (!gaId.matches("G-[A-Z0-9]{4,15}")) gaId = "";

                    return ResponseEntity.ok(java.util.Map.of(
                            "nombre", negocio.getNombre(),
                            "cbu", negocio.getCbu() != null ? negocio.getCbu() : "",
                            "alias", negocio.getAlias() != null ? negocio.getAlias() : "",
                            "costoEnvio", negocio.getCostoEnvio() != null ? negocio.getCostoEnvio() : 0.0,
                            "costoServicio", negocio.getCostoServicio() != null ? negocio.getCostoServicio() : 0.0,
                            "whatsapp", negocio.getTelefonoWhatsapp() != null ? negocio.getTelefonoWhatsapp() : "",
                            "mercadoPagoHabilitado", mpHabilitado,
                            // Ruta del logo servido por el propio sitio (ej: /logos/smisan.jpg) o URL completa
                            "logoUrl", negocio.getLogoUrl() != null ? negocio.getLogoUrl() : "",
                            "googleAnalyticsId", gaId
                    ));
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
