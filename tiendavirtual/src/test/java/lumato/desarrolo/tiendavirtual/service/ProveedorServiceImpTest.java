package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.dto.AumentoProveedorDTO;
import lumato.desarrolo.tiendavirtual.model.AumentoProveedor;
import lumato.desarrolo.tiendavirtual.model.Negocio;
import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.model.Proveedor;
import lumato.desarrolo.tiendavirtual.repository.AumentoProveedorRepository;
import lumato.desarrolo.tiendavirtual.repository.ProductoRepository;
import lumato.desarrolo.tiendavirtual.repository.ProveedorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProveedorServiceImpTest {

    @Mock private ProveedorRepository proveedorRepository;
    @Mock private ProductoRepository productoRepository;
    @Mock private AumentoProveedorRepository aumentoRepository;
    @Mock private AuthService authService;

    @InjectMocks private ProveedorServiceImp service;

    private Proveedor proveedor;
    private Producto conOferta;
    private Producto sinCosto;

    @BeforeEach
    void preparar() {
        Negocio negocio = new Negocio();
        negocio.setId(1L);
        proveedor = new Proveedor();
        proveedor.setId(7L);
        proveedor.setNegocio(negocio);
        when(authService.obtenerNegocioDelUsuarioActual()).thenReturn(negocio);
        when(proveedorRepository.findByIdAndNegocioId(7L, 1L)).thenReturn(Optional.of(proveedor));

        conOferta = new Producto();
        conOferta.setPpp(500.0);
        conOferta.setPrecio(1000.0);
        conOferta.setPrecioOferta(900.0);

        sinCosto = new Producto();
        sinCosto.setPrecio(1234.0);

        when(productoRepository.findByProveedorIdAndNegocioIdOrderByNombreAsc(7L, 1L)).thenReturn(List.of(conOferta, sinCosto));
    }

    private AumentoProveedorDTO pedido(double porcentaje, String aplicarA, int redondeo, boolean ofertas) {
        AumentoProveedorDTO dto = new AumentoProveedorDTO();
        dto.setPorcentaje(porcentaje);
        dto.setAplicarA(aplicarA);
        dto.setRedondeo(redondeo);
        dto.setAjustarOfertas(ofertas);
        return dto;
    }

    @Test
    void aumentaCostoYPrecioRedondeandoHaciaArriba() {
        int cantidad = service.aumentarPrecios(7L, pedido(7, "AMBOS", 50, true));

        assertEquals(2, cantidad);
        assertEquals(535.0, conOferta.getPpp());          // el costo no se redondea a múltiplos
        assertEquals(1100.0, conOferta.getPrecio());      // 1070 -> 1100
        assertEquals(1000.0, conOferta.getPrecioOferta()); // 963 -> 1000
        assertNull(sinCosto.getPpp());
        assertEquals(1350.0, sinCosto.getPrecio());       // 1320.38 -> 1350

        ArgumentCaptor<AumentoProveedor> registro = ArgumentCaptor.forClass(AumentoProveedor.class);
        verify(aumentoRepository).save(registro.capture());
        assertEquals(7.0, registro.getValue().getPorcentaje());
        assertEquals(2, registro.getValue().getCantidadProductos());
        assertSame(proveedor, registro.getValue().getProveedor());
    }

    @Test
    void soloCostoNoTocaPreciosNiOfertas() {
        service.aumentarPrecios(7L, pedido(10, "COSTO", 100, true));

        assertEquals(550.0, conOferta.getPpp());
        assertEquals(1000.0, conOferta.getPrecio());
        assertEquals(900.0, conOferta.getPrecioOferta());
    }

    @Test
    void sinAjustarOfertasLasDejaIgual() {
        service.aumentarPrecios(7L, pedido(10, "PRECIO", 0, false));

        assertEquals(500.0, conOferta.getPpp());
        assertEquals(1100.0, conOferta.getPrecio());
        assertEquals(900.0, conOferta.getPrecioOferta());
        assertEquals(1357.4, sinCosto.getPrecio());
    }

    @Test
    void rechazaValoresInvalidos() {
        assertThrows(IllegalArgumentException.class, () -> service.aumentarPrecios(7L, pedido(0, "AMBOS", 0, false)));
        assertThrows(IllegalArgumentException.class, () -> service.aumentarPrecios(7L, pedido(10, "OTRO", 0, false)));
        assertThrows(IllegalArgumentException.class, () -> service.aumentarPrecios(7L, pedido(10, "AMBOS", 25, false)));
        verify(productoRepository, never()).saveAll(any());
    }

    @Test
    void redondeoNoSubeUnPrecioQueYaEsMultiplo() {
        assertEquals(1100.0, ProveedorServiceImp.redondearPrecio(1100.0000000001, 100));
        assertEquals(1234.57, ProveedorServiceImp.redondearPrecio(1234.567, 0));
    }
}
