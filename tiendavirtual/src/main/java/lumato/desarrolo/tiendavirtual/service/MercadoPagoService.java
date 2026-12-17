package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.dto.EstadoPagoDTO;
import lumato.desarrolo.tiendavirtual.model.Pedido;

public interface MercadoPagoService {
    /** Genera el link y deja guardados en el pedido la referencia, el link y su vencimiento. */
    String crearLinkDePago(Pedido pedido, String origin);

    /** Aviso (webhook) de MP. Si algo falla lanza la excepción, para que MP lo vuelva a mandar. */
    void procesarNotificacion(Long paymentId, Long negocioId);

    /** Le pregunta a MP cómo está el pago de un pedido del propio cliente. */
    EstadoPagoDTO verificarPago(Long pedidoId, Long paymentId, Long usuarioId);

    /** Consulta en MP los pagos de un pedido pendiente y registra lo que encuentre. */
    void actualizarPago(Pedido pedido);

    /** Cancela un pedido vencido solo después de confirmar con MP que nadie lo pagó. */
    void resolverVencido(Pedido pedido);
}
