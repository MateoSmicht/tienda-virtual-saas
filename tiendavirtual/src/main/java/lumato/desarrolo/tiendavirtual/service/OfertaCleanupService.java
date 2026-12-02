package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.model.Producto;
import lumato.desarrolo.tiendavirtual.repository.ProductoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class OfertaCleanupService {

    @Autowired
    private ProductoRepository productoRepository;

    // Se ejecuta automáticamente cada 60 segundos comparando en UTC
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void caducarOfertasVencidas() {
        LocalDateTime ahoraUtc = LocalDateTime.now(ZoneOffset.UTC);
        List<Producto> ofertasVencidas = productoRepository.findByEsOfertaTrueAndFechaFinOfertaBefore(ahoraUtc);

        if (!ofertasVencidas.isEmpty()) {
            for (Producto p : ofertasVencidas) {
                p.setEsOferta(false);
                p.setPrecioOferta(null);
                p.setFechaFinOferta(null);
                productoRepository.save(p);
                System.out.println("⏰ Oferta caducada automáticamente para producto #" + p.getId() + " - " + p.getNombre() + " (Negocio: " + (p.getNegocio() != null ? p.getNegocio().getNombre() : "N/A") + ")");
            }
        }
    }
}
