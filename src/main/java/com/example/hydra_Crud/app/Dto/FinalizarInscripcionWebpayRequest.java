package com.example.hydra_Crud.app.Dto;

public record FinalizarInscripcionWebpayRequest(
        Integer idSuscripcion,
        String token,
        String pacienteRunP
) {
}
