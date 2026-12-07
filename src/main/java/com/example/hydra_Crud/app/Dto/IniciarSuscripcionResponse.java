package com.example.hydra_Crud.app.Dto;

public record IniciarSuscripcionResponse(
        Integer idSuscripcion,
        String paypalSubscriptionId,
        String approvalUrl
) {
}
