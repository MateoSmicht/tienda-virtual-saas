package lumato.desarrolo.tiendavirtual.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Mercadería con stock que no se vende ni se repone hace tiempo. */
public record StockParadoDTO(int dias, long cantidad, double totalInvertido, List<Item> productos) {
    public record Item(Long id, String nombre, int stock, double invertido, LocalDateTime ultimoMovimiento) {}
}
