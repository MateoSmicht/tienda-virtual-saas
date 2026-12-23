package lumato.desarrolo.tiendavirtual.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Pedidos online por preparar o listos para entregar, y lo cargado en la compra del mayorista. */
public record PickingDTO(List<PedidoParaPreparar> pedidos, List<Comprado> compra) {

    /**
     * preparadoEn: null mientras se está preparando.
     * montoFaltante: lo que ya pagó el cliente por productos que no se consiguieron.
     * ajusteCobro: diferencia por cambios hechos después de pagar (positiva: hay que cobrarla).
     */
    public record PedidoParaPreparar(Long id, LocalDateTime fecha, String cliente, String telefono, String mensaje,
                                     String estado, String metodoPago, double total, boolean revisarCobro,
                                     LocalDateTime preparadoEn, String faltantes, Double montoFaltante, Double ajusteCobro,
                                     List<Item> items) {}

    /** reemplazaA: nombre del producto que se cambió por este. */
    public record Item(Long id, ProductoPicking producto, int cantidad, int preparada, boolean enMayorista, double precio,
                       boolean agregado, String reemplazaA) {}

    public record ProductoPicking(Long id, String nombre, String codigoBarra, String imagenUrl, Double costo, boolean controlaStock) {}

    public record Comprado(ProductoPicking producto, int cantidad, Double costo) {}

    public record CambioItem(Integer preparada, Boolean enMayorista) {}

    /** mismoPrecio: solo al reemplazar, para cobrar lo mismo que el producto original. */
    public record ProductoElegido(Long productoId, Integer cantidad, Boolean mismoPrecio) {}

    public record CambioCompra(Integer cantidad, Double costo) {}

    public record PedidosElegidos(List<Long> pedidoIds) {}

    /** Cómo quedó repartida la compra. */
    public record CompraTerminada(double total, List<PedidoRepartido> pedidos, List<Renglon> sobrantes) {}

    public record PedidoRepartido(Long id, String cliente, boolean completo, List<Renglon> productos) {}

    public record Renglon(String nombre, int cantidad) {}
}
