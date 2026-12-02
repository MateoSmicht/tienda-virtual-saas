package lumato.desarrolo.tiendavirtual.dto;

import lombok.Data;

import java.time.Instant;

@Data
public class OfertaDTO {

    private Double porcentaje; // Ej: 10.0 para un 10%
    private Double precioFijo; // Ej: 1000.0 para clavarlo en ese precio

    // Instante exacto en UTC (ISO-8601 con 'Z', ej: 2026-12-02T15:33:00.000Z). null = permanente
    private Instant fechaFinOferta;

}
