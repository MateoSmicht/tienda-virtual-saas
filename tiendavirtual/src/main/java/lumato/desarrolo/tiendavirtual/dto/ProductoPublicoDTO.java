package lumato.desarrolo.tiendavirtual.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public record ProductoPublicoDTO(
        Long id,
        String nombre,
        String descripcion,
        Double precio,
        Boolean esOferta,
        Double precioOferta,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss'Z'")
        LocalDateTime fechaFinOferta,
        String imagenUrl,
        String codigoBarra,
        Integer stock
) {}
