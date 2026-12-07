package com.example.hydra_Crud.app.Dto;

import java.math.BigDecimal;

public record CrearOrdenResponse(
        String orderId,
        String approvalUrl,
        String moneda,
        BigDecimal monto
) {
}
