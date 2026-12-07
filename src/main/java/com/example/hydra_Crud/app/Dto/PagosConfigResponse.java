package com.example.hydra_Crud.app.Dto;

import java.util.List;

public record PagosConfigResponse(
        String paypalClientId,
        String paypalCurrency,
        String paypalEnv,
        boolean paypalEnabled,
        boolean webpayEnabled,
        List<String> monedas
) {
}
