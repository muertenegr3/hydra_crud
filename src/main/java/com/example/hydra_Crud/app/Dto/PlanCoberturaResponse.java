package com.example.hydra_Crud.app.Dto;

import java.math.BigDecimal;

public record PlanCoberturaResponse(
        String tipo,
        String descripcion,
        Integer eventosPorAnio,
        BigDecimal deducibleUsd,
        Integer deducibleClp,
        BigDecimal limiteUsd,
        Integer limiteClp
) {
}
