package lumato.desarrolo.tiendavirtual.dto;

import java.time.LocalDate;
import java.util.List;

/** Todo lo que muestra Estadísticas para un rango de fechas. Solo cuenta lo cobrado (PAGADO o ENTREGADO). */
public record ResumenPeriodoDTO(
        LocalDate desde,
        LocalDate hasta,
        Totales actual,
        // Mismo largo, justo antes. Si el período todavía no terminó, se corta a la misma hora.
        // null si el local empezó a vender después de esa fecha
        Totales anterior,
        double envios,
        double servicio,
        String agrupadoPor, // HORA, DIA o SEMANA
        List<Punto> serie,
        List<Grupo> mediosDePago,
        List<Grupo> canales, // LOCAL y ONLINE
        List<Grupo> categorias,
        List<ProductoVendido> masVendidos,
        List<ProductoVendido> masGanancia,
        long[] ventasPorHora) {

    /**
     * ganancia: venta menos costo de los productos que tienen costo cargado; null si ninguno lo tiene.
     * sinCosto: lo vendido en productos sin costo, que queda afuera de la ganancia.
     * costoEstimado: hay ventas viejas, sin el costo guardado, calculadas con el costo actual del producto.
     */
    public record Totales(double vendido, long ventas, long unidades, double ticketPromedio,
                          Double ganancia, Double margen, double sinCosto, boolean costoEstimado) {}

    public record Punto(String etiqueta, String detalle, double vendido, double ganancia, long ventas) {}

    public record Grupo(String nombre, double vendido, long cantidad) {}

    public record ProductoVendido(Long id, String nombre, long unidades, double vendido, Double ganancia, Double margen) {}
}
