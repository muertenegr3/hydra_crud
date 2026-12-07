package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Dto.PlanCoberturaResponse;
import com.example.hydra_Crud.app.Dto.PlanResponse;
import com.example.hydra_Crud.app.Entity.Plan;
import com.example.hydra_Crud.app.Entity.PlanCobertura;
import com.example.hydra_Crud.app.Repository.PlanCoberturaRepository;
import com.example.hydra_Crud.app.Repository.PlanRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/planes")
@CrossOrigin("*")
public class PlanController {

    private final PlanRepository planRepository;
    private final PlanCoberturaRepository coberturaRepository;

    public PlanController(PlanRepository planRepository,
                          PlanCoberturaRepository coberturaRepository) {
        this.planRepository = planRepository;
        this.coberturaRepository = coberturaRepository;
    }

    @GetMapping
    public List<PlanResponse> listarActivos() {
        return planRepository.findByActivoTrueOrderByOrdenAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{codigo}")
    public ResponseEntity<PlanResponse> obtenerPorCodigo(@PathVariable String codigo) {
        return planRepository.findByCodigo(codigo.trim().toUpperCase())
                .filter(plan -> Boolean.TRUE.equals(plan.getActivo()))
                .map(plan -> ResponseEntity.ok(toResponse(plan)))
                .orElse(ResponseEntity.notFound().build());
    }

    private PlanResponse toResponse(Plan plan) {
        List<PlanCoberturaResponse> coberturas = coberturaRepository
                .findByPlanIdPlanAndActivoTrueOrderByIdCoberturaAsc(plan.getIdPlan())
                .stream()
                .map(this::toCoberturaResponse)
                .toList();

        return new PlanResponse(
                plan.getIdPlan(),
                plan.getCodigo(),
                plan.getNombre(),
                plan.getDescripcion(),
                plan.getPrecioUsdMensual(),
                plan.getPrecioUsdAnual(),
                plan.getPrecioClpMensual(),
                plan.getPrecioClpAnual(),
                coberturas
        );
    }

    private PlanCoberturaResponse toCoberturaResponse(PlanCobertura cobertura) {
        return new PlanCoberturaResponse(
                cobertura.getTipo(),
                cobertura.getDescripcion(),
                cobertura.getEventosPorAnio(),
                cobertura.getDeducibleUsd(),
                cobertura.getDeducibleClp(),
                cobertura.getLimiteUsd(),
                cobertura.getLimiteClp()
        );
    }
}
