package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.model.Pedido;
import lumato.desarrolo.tiendavirtual.repository.PedidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class PedidoCleanupService {

    // Margen para quien empezó a pagar justo antes de que venciera el link
    private static final int MARGEN_MINUTOS = 5;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private MercadoPagoService mercadoPagoService;

    // Cada 30 segundos le pregunta a MP por los pedidos que esperan el pago. Así se acreditan aunque el
    // aviso no llegue (en local nunca llega) y el cliente cierre Mercado Pago sin volver a la tienda.
    @Scheduled(initialDelayString = "${pagos.consulta.ms:30000}", fixedDelayString = "${pagos.consulta.ms:30000}")
    public void confirmarPagosPendientes() {
        for (Pedido pedido : pedidoRepository.buscarEsperandoPago(limite())) {
            try {
                mercadoPagoService.actualizarPago(pedido);
            } catch (Exception e) {
                System.err.println("No se pudo consultar el pago del pedido #" + pedido.getId() + ": " + e.getMessage());
            }
        }
    }

    private static LocalDateTime limite() {
        return LocalDateTime.now().minusMinutes(MercadoPagoServiceImp.MINUTOS_PARA_PAGAR + MARGEN_MINUTOS);
    }

    // Cada 5 minutos revisa los pedidos de Mercado Pago (web y mostrador) que vencieron sin pagarse
    @Scheduled(fixedRate = 300000)
    public void cancelarPedidosHuerfanos() {
        for (Pedido pedido : pedidoRepository.buscarVencidosSinPago(limite())) {
            try {
                mercadoPagoService.resolverVencido(pedido);
            } catch (Exception e) {
                // Un pedido con problemas no frena a los demás
                System.err.println("No se pudo resolver el pedido vencido #" + pedido.getId() + ": " + e.getMessage());
            }
        }
    }
}
