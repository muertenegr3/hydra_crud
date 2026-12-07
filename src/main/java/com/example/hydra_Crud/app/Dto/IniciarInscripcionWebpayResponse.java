package com.example.hydra_Crud.app.Dto;

public record IniciarInscripcionWebpayResponse(
        Integer idSuscripcion,
        String token,
        String urlWebpay
) {
}
