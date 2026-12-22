package lumato.desarrolo.tiendavirtual.controller;

import lumato.desarrolo.tiendavirtual.dto.ProductoStatDTO;
import lumato.desarrolo.tiendavirtual.dto.ResumenInicioDTO;
import lumato.desarrolo.tiendavirtual.dto.StockParadoDTO;
import lumato.desarrolo.tiendavirtual.service.EstadisticasService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/estadisticas")
public class EstadisticasController {

    @Autowired
    private EstadisticasService estadisticasService;

    @GetMapping("/inicio")
    public ResponseEntity<ResumenInicioDTO> inicio() {
        return ResponseEntity.ok(estadisticasService.resumenInicio());
    }

    @GetMapping("/periodo")
    public ResponseEntity<?> periodo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        try {
            return ResponseEntity.ok(estadisticasService.resumenPeriodo(desde, hasta));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/stock-parado")
    public ResponseEntity<StockParadoDTO> stockParado() {
        return ResponseEntity.ok(estadisticasService.stockParado());
    }

    @GetMapping("/producto/{id}")
    public ResponseEntity<ProductoStatDTO> producto(@PathVariable Long id) {
        return estadisticasService.historialDeProducto(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
