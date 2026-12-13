package lumato.desarrolo.tiendavirtual.controller;


import lumato.desarrolo.tiendavirtual.dto.AumentoProveedorDTO;
import lumato.desarrolo.tiendavirtual.model.AumentoProveedor;
import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.model.Proveedor;
import lumato.desarrolo.tiendavirtual.service.ProveedorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/proveedores")
public class ProveedorController {

    @Autowired
    private ProveedorService service;

    @GetMapping
    public List<Proveedor> listar() { return service.listarTodos(); }

    @PostMapping
    public Proveedor crear(@RequestBody Proveedor proveedor) { return service.guardar(proveedor); }

    @PutMapping("/{id}")
    public Proveedor modificar(@PathVariable Long id, @RequestBody Proveedor p) { return service.modificar(id, p); }

    @DeleteMapping("/{id}")
    public void eliminar(@PathVariable Long id) { service.eliminar(id); }

    // Cantidad de productos y último aumento de cada proveedor
    @GetMapping("/resumen")
    public List<Map<String, Object>> resumen() { return service.resumen(); }

    // Productos asociados (para la vista previa del aumento)
    @GetMapping("/{id}/productos")
    public List<Producto> productos(@PathVariable Long id) { return service.listarProductos(id); }

    @GetMapping("/{id}/aumentos")
    public List<AumentoProveedor> aumentos(@PathVariable Long id) { return service.listarAumentos(id); }

    // ENDPOINT DE AUMENTO MASIVO
    @PutMapping("/{id}/aumentar-precios")
    public ResponseEntity<?> aumentarPrecios(@PathVariable Long id, @RequestBody AumentoProveedorDTO dto) {
        try {
            int cantidad = service.aumentarPrecios(id, dto);
            return ResponseEntity.ok(Map.of("mensaje", "Precios actualizados correctamente", "cantidad", cantidad));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
