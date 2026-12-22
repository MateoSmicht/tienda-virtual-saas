package lumato.desarrolo.tiendavirtual.dto;

import java.util.List;

/** Lo que el comerciante necesita ver apenas entra al panel. */
public record ResumenInicioDTO(
        ResumenPeriodoDTO.Totales hoy,
        ResumenPeriodoDTO.Totales ayer, // hasta esta misma hora
        ResumenPeriodoDTO.Totales mes,
        long porPreparar,      // pedidos web pagados sin entregar
        long porCobrar,        // pedidos web que esperan que el local confirme el pago
        double montoPorCobrar,
        long cobrosParaRevisar, // con alerta de Mercado Pago
        long porReponerTotal,
        List<ParaReponer> porReponer) {

    /** diasRestantes: para cuánto alcanza al ritmo de las últimas dos semanas (0 = agotado). */
    public record ParaReponer(Long id, String nombre, int stock, long vendidos, int diasRestantes) {}
}
