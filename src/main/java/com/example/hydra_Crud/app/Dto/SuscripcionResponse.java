package com.example.hydra_Crud.app.Dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record SuscripcionResponse(
        Integer idSuscripcion,
        String planCodigo,
        String planNombre,
        String ciclo,
        String gateway,
        String moneda,
        String estado,
        String tarjetaTipo,
        String tarjetaUltimos4,
        String paypalSubscriptionId,
        LocalDateTime fechaInicio,
        LocalDate proximoCobro,
        LocalDateTime fechaCancelacion
) {
}
