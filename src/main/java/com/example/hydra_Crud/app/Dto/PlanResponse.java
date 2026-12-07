package com.example.hydra_Crud.app.Dto;

import java.math.BigDecimal;
import java.util.List;

public record PlanResponse(
        Integer idPlan,
        String codigo,
        String nombre,
        String descripcion,
        BigDecimal precioUsdMensual,
        BigDecimal precioUsdAnual,
        Integer precioClpMensual,
        Integer precioClpAnual,
        List<PlanCoberturaResponse> coberturas
) {
}
