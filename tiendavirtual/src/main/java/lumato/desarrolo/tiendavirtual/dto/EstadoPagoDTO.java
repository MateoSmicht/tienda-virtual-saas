package lumato.desarrolo.tiendavirtual.dto;

/**
 * Lo que ve el comprador al volver de Mercado Pago.
 * situacion: PAGADO, PENDIENTE (MP lo está procesando), EN_REVISION (pagó, pero el local tiene que
 * revisarlo), SIN_PAGAR o CANCELADO. linkDePago solo viene si todavía se puede pagar.
 */
public record EstadoPagoDTO(Long id, String situacion, Double total, String linkDePago) {
}
