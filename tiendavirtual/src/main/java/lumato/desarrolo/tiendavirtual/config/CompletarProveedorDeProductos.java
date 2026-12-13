package lumato.desarrolo.tiendavirtual.config;

import lumato.desarrolo.tiendavirtual.model.MovimientoStock;
import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.repository.MovimientoStockRepository;
import lumato.desarrolo.tiendavirtual.repository.ProductoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

// Al arrancar: a los productos sin proveedor les asigna el de su boleta más reciente.
// Antes las boletas guardaban el proveedor pero el producto no; esto completa lo ya cargado.
// Solo toca productos sin proveedor, así que correrlo varias veces no cambia nada.
@Component
public class CompletarProveedorDeProductos implements ApplicationRunner {

    @Autowired
    private MovimientoStockRepository movimientoStockRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Set<Long> yaAsignados = new HashSet<>();
        for (MovimientoStock m : movimientoStockRepository.comprasConProveedorDeProductosSinProveedor()) {
            Producto producto = m.getProducto();
            if (yaAsignados.add(producto.getId())) {
                producto.setProveedor(m.getProveedor());
                productoRepository.save(producto);
            }
        }
        if (!yaAsignados.isEmpty()) {
            System.out.println("Proveedores: se asociaron " + yaAsignados.size() + " producto(s) a su proveedor según las boletas cargadas.");
        }
    }
}
