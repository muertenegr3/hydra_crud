package com.example.hydra_Crud.app.Dto;

import java.time.LocalDate;

public record WebpayCobroResponse(
        Integer idSuscripcion,
        String estado,
        String inscripcionEstado,
        String tarjetaTipo,
        String tarjetaUltimos4,
        LocalDate proximoCobro,
        Integer idPago,
        Integer responseCode,
        String mensaje
) {
}
