package lumato.desarrolo.tiendavirtual.dto;

import lombok.Data;

@Data
public class KpiDTO {
    private Double ingresosMes;
    private Double porcentajeMes;
    private Long ventasHoy;
    private Double porcentajeHoy;

    private Double enviosMes;
    private Double serviciosMes;
    private Double enviosHistorico;
    private Double serviciosHistorico;
}
