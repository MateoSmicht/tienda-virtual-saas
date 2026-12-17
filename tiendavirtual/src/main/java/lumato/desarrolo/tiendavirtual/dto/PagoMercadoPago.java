package lumato.desarrolo.tiendavirtual.dto;

import java.math.BigDecimal;

/** Los datos de un pago de Mercado Pago que le importan al sistema. */
public record PagoMercadoPago(Long id, String referencia, String estado, String detalle,
                              BigDecimal monto, String moneda) {

    public boolean aprobado() {
        return "approved".equals(estado);
    }

    /** Todavía puede terminar aprobado: no hay que cancelar el pedido. */
    public boolean enProceso() {
        return "pending".equals(estado) || "in_process".equals(estado) || "authorized".equals(estado);
    }

    public boolean rechazado() {
        return "rejected".equals(estado) || "cancelled".equals(estado);
    }
}
