package lumato.desarrolo.tiendavirtual.service;


import lumato.desarrolo.tiendavirtual.dto.AumentoProveedorDTO;
import lumato.desarrolo.tiendavirtual.model.AumentoProveedor;
import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.model.Proveedor;

import java.util.List;
import java.util.Map;

public interface ProveedorService {
    List<Proveedor> listarTodos();
    Proveedor guardar(Proveedor proveedor);
    Proveedor obtenerPorId(Long id);
    void eliminar(Long id);
    Proveedor modificar(Long id, Proveedor proveedorModificado);

    // Productos asociados al proveedor (por las boletas cargadas o elegido al editar el producto)
    List<Producto> listarProductos(Long proveedorId);

    // Aplica el aumento y lo deja registrado. Devuelve cuántos productos cambiaron.
    int aumentarPrecios(Long proveedorId, AumentoProveedorDTO dto);

    List<AumentoProveedor> listarAumentos(Long proveedorId);

    // Por proveedor: cantidad de productos y último aumento
    List<Map<String, Object>> resumen();
}
