package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.dto.ProductoStatDTO;
import lumato.desarrolo.tiendavirtual.dto.ResumenInicioDTO;
import lumato.desarrolo.tiendavirtual.dto.ResumenPeriodoDTO;
import lumato.desarrolo.tiendavirtual.dto.StockParadoDTO;

import java.time.LocalDate;
import java.util.Optional;

public interface EstadisticasService {
    ResumenInicioDTO resumenInicio();
    ResumenPeriodoDTO resumenPeriodo(LocalDate desde, LocalDate hasta);
    StockParadoDTO stockParado();
    Optional<ProductoStatDTO> historialDeProducto(Long productoId);
}
