package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.model.Pedido;

public interface MercadoPagoService {
    String crearLinkDePago(Pedido pedido);
    String crearLinkDePago(Pedido pedido, String origin);
    void procesarNotificacion(Long paymentId, Long negocioId);
}
