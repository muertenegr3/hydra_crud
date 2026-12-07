package com.example.hydra_Crud.app.Dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record SiniestroResponse(
        Integer idSiniestro,
        Integer suscripcionId,
        String pacienteRunP,
        String tipo,
        String descripcion,
        String estado,
        List<String> imagenes,
        List<String> imagenesUrls,
        Integer montoEstimadoClp,
        BigDecimal montoEstimadoUsd,
        Integer deducibleClp,
        BigDecimal deducibleUsd,
        String observaciones,
        String resueltoPor,
        LocalDateTime creadoEn,
        LocalDateTime resueltoEn
) {
}
