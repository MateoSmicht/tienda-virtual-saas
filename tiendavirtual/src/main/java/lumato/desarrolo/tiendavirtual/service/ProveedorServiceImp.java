package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.dto.AumentoProveedorDTO;
import lumato.desarrolo.tiendavirtual.model.AumentoProveedor;
import lumato.desarrolo.tiendavirtual.model.Negocio;
import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.model.Proveedor;
import lumato.desarrolo.tiendavirtual.model.Usuario;
import lumato.desarrolo.tiendavirtual.repository.AumentoProveedorRepository;
import lumato.desarrolo.tiendavirtual.repository.ProductoRepository;
import lumato.desarrolo.tiendavirtual.repository.ProveedorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProveedorServiceImp implements ProveedorService {

    private static final Set<String> APLICAR_A_VALIDOS = Set.of("AMBOS", "COSTO", "PRECIO");
    private static final Set<Integer> REDONDEOS_VALIDOS = Set.of(0, 10, 50, 100);

    @Autowired
    private ProveedorRepository repository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private AumentoProveedorRepository aumentoRepository;

    @Autowired
    private AuthService authService;

    @Override
    public List<Proveedor> listarTodos() {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        return repository.findByNegocioId(negocioId);
    }

    @Override
    public Proveedor guardar(Proveedor proveedor) {
        Negocio negocioActual = authService.obtenerNegocioDelUsuarioActual();

        proveedor.setNegocio(negocioActual);
        return repository.save(proveedor);
    }

    @Override
    public Proveedor obtenerPorId(Long id) {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();
        return repository.findByIdAndNegocioId(id, negocioId)
                .orElseThrow(() -> new RuntimeException("Proveedor no encontrado o no tienes permisos para verlo."));
    }

    @Override
    @Transactional
    public void eliminar(Long id) {
        Proveedor proveedor = obtenerPorId(id);
        Long negocioId = proveedor.getNegocio().getId();
        // Los productos quedan sin proveedor y se borra su registro de aumentos
        productoRepository.desasociarProveedor(id, negocioId);
        aumentoRepository.borrarPorProveedor(id, negocioId);
        repository.delete(proveedor);
    }

    @Override
    public Proveedor modificar(Long id, Proveedor modificado) {
        Proveedor existente = obtenerPorId(id);

        existente.setNombre(modificado.getNombre());
        existente.setContacto(modificado.getContacto());
        existente.setTelefono(modificado.getTelefono());
        existente.setEmail(modificado.getEmail());
        existente.setDireccion(modificado.getDireccion());

        return repository.save(existente);
    }

    @Override
    public List<Producto> listarProductos(Long proveedorId) {
        Proveedor proveedor = obtenerPorId(proveedorId); // valida que sea del negocio
        return productoRepository.findByProveedorIdAndNegocioIdOrderByNombreAsc(proveedor.getId(), proveedor.getNegocio().getId());
    }

    @Override
    @Transactional
    public int aumentarPrecios(Long proveedorId, AumentoProveedorDTO dto) {
        Double porcentaje = dto.getPorcentaje();
        if (porcentaje == null || porcentaje == 0 || porcentaje <= -100 || porcentaje > 1000) {
            throw new IllegalArgumentException("Ingresá un porcentaje válido.");
        }
        String aplicarA = dto.getAplicarA() == null ? "AMBOS" : dto.getAplicarA().toUpperCase();
        if (!APLICAR_A_VALIDOS.contains(aplicarA)) {
            throw new IllegalArgumentException("Opción de aumento no válida.");
        }
        int redondeo = dto.getRedondeo() == null ? 0 : dto.getRedondeo();
        if (!REDONDEOS_VALIDOS.contains(redondeo)) {
            throw new IllegalArgumentException("Redondeo no válido.");
        }
        boolean ajustarOfertas = Boolean.TRUE.equals(dto.getAjustarOfertas());

        Proveedor proveedor = obtenerPorId(proveedorId);
        Long negocioId = proveedor.getNegocio().getId();
        double factor = 1 + (porcentaje / 100.0);

        List<Producto> productos = productoRepository.findByProveedorIdAndNegocioIdOrderByNombreAsc(proveedorId, negocioId);
        for (Producto p : productos) {
            if (!"PRECIO".equals(aplicarA) && p.getPpp() != null) {
                p.setPpp(redondear2(p.getPpp() * factor));
            }
            if (!"COSTO".equals(aplicarA)) {
                if (p.getPrecio() != null) {
                    p.setPrecio(redondearPrecio(p.getPrecio() * factor, redondeo));
                }
                if (ajustarOfertas && p.getPrecioOferta() != null) {
                    p.setPrecioOferta(redondearPrecio(p.getPrecioOferta() * factor, redondeo));
                }
            }
        }
        productoRepository.saveAll(productos);

        AumentoProveedor registro = new AumentoProveedor();
        registro.setFecha(LocalDateTime.now(ZoneOffset.UTC));
        registro.setPorcentaje(porcentaje);
        registro.setAplicarA(aplicarA);
        registro.setRedondeo(redondeo);
        registro.setAjustoOfertas(ajustarOfertas && !"COSTO".equals(aplicarA));
        registro.setCantidadProductos(productos.size());
        registro.setUsuarioEmail(emailUsuarioActual());
        registro.setProveedor(proveedor);
        registro.setNegocio(proveedor.getNegocio());
        aumentoRepository.save(registro);

        return productos.size();
    }

    @Override
    public List<AumentoProveedor> listarAumentos(Long proveedorId) {
        Proveedor proveedor = obtenerPorId(proveedorId);
        return aumentoRepository.findByProveedorIdAndNegocioIdOrderByFechaDesc(proveedorId, proveedor.getNegocio().getId());
    }

    @Override
    public List<Map<String, Object>> resumen() {
        Long negocioId = authService.obtenerNegocioDelUsuarioActual().getId();

        Map<Long, Long> cantidades = new HashMap<>();
        for (Object[] fila : productoRepository.contarProductosPorProveedor(negocioId)) {
            cantidades.put((Long) fila[0], (Long) fila[1]);
        }
        // La lista viene ordenada del más nuevo al más viejo: nos quedamos con el primero de cada proveedor
        Map<Long, AumentoProveedor> ultimos = new HashMap<>();
        for (AumentoProveedor a : aumentoRepository.findByNegocioIdOrderByFechaDesc(negocioId)) {
            ultimos.putIfAbsent(a.getProveedor().getId(), a);
        }

        List<Map<String, Object>> resultado = new ArrayList<>();
        for (Proveedor p : repository.findByNegocioId(negocioId)) {
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("proveedorId", p.getId());
            fila.put("cantidadProductos", cantidades.getOrDefault(p.getId(), 0L));
            AumentoProveedor ultimo = ultimos.get(p.getId());
            fila.put("ultimoAumentoFecha", ultimo != null ? ultimo.getFecha().withNano(0).toString() + "Z" : null);
            fila.put("ultimoAumentoPorcentaje", ultimo != null ? ultimo.getPorcentaje() : null);
            resultado.add(fila);
        }
        return resultado;
    }

    // Mismo redondeo que muestra la vista previa del panel
    static double redondear2(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    // Redondeo hacia arriba al múltiplo elegido (0 = solo 2 decimales)
    static double redondearPrecio(double valor, int multiplo) {
        if (multiplo <= 0) return redondear2(valor);
        return Math.ceil(redondear2(valor) / multiplo) * multiplo;
    }

    private String emailUsuarioActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Usuario usuario) {
            return usuario.getEmail();
        }
        return null;
    }
}
