package com.example.hydra_Crud.app.Dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PagoResponse(
        Integer idPago,
        BigDecimal monto,
        String moneda,
        LocalDate fecha,
        String gateway,
        String tipo,
        String estado,
        String referencia,
        String paypalOrderId,
        String paypalCaptureId
) {
}
