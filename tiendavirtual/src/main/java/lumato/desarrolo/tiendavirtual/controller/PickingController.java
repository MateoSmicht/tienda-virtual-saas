package lumato.desarrolo.tiendavirtual.controller;

import lumato.desarrolo.tiendavirtual.dto.PickingDTO;
import lumato.desarrolo.tiendavirtual.service.PickingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/picking")
public class PickingController {

    @Autowired
    private PickingService pickingService;

    @GetMapping
    public PickingDTO ver() {
        return pickingService.ver();
    }

    @PutMapping("/pedidos/{pedidoId}/items/{itemId}")
    public ResponseEntity<Void> cambiarItem(@PathVariable Long pedidoId, @PathVariable Long itemId,
                                            @RequestBody PickingDTO.CambioItem cambio) {
        pickingService.cambiarItem(pedidoId, itemId, cambio);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pedidos/{pedidoId}/items")
    public ResponseEntity<Void> agregar(@PathVariable Long pedidoId, @RequestBody PickingDTO.ProductoElegido elegido,
                                        @RequestHeader("Authorization") String authHeader) {
        pickingService.agregar(pedidoId, elegido, authHeader);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pedidos/{pedidoId}/items/{itemId}/reemplazar")
    public ResponseEntity<Void> reemplazar(@PathVariable Long pedidoId, @PathVariable Long itemId,
                                           @RequestBody PickingDTO.ProductoElegido elegido,
                                           @RequestHeader("Authorization") String authHeader) {
        pickingService.reemplazar(pedidoId, itemId, elegido, authHeader);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pedidos/{pedidoId}/items/{itemId}/deshacer")
    public ResponseEntity<Void> deshacer(@PathVariable Long pedidoId, @PathVariable Long itemId,
                                         @RequestHeader("Authorization") String authHeader) {
        pickingService.deshacer(pedidoId, itemId, authHeader);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pedidos/{pedidoId}/cerrar")
    public ResponseEntity<Void> cerrar(@PathVariable Long pedidoId) {
        pickingService.cerrar(pedidoId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pedidos/{pedidoId}/reabrir")
    public ResponseEntity<Void> reabrir(@PathVariable Long pedidoId) {
        pickingService.reabrir(pedidoId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pedidos/{pedidoId}/cancelar")
    public ResponseEntity<Void> cancelar(@PathVariable Long pedidoId) {
        pickingService.cancelar(pedidoId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mayorista")
    public ResponseEntity<Void> llevarAlMayorista(@RequestBody PickingDTO.PedidosElegidos elegidos) {
        pickingService.llevarAlMayorista(elegidos.pedidoIds());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/compra/{productoId}")
    public ResponseEntity<Void> cambiarCompra(@PathVariable Long productoId, @RequestBody PickingDTO.CambioCompra cambio) {
        pickingService.cambiarCompra(productoId, cambio);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/compra/terminar")
    public PickingDTO.CompraTerminada terminarCompra(@RequestParam(defaultValue = "false") boolean enMiLocal,
                                                     @RequestHeader("Authorization") String authHeader) {
        return pickingService.terminarCompra(enMiLocal, authHeader);
    }

    // El mensaje llega a la pantalla: explica por qué no se pudo
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> noSePuede(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}
