package com.example.hydra_Crud.app.Dto;

public record IniciarInscripcionWebpayRequest(
        Integer idPlan,
        String ciclo,
        String pacienteRunP,
        String email
) {
}
