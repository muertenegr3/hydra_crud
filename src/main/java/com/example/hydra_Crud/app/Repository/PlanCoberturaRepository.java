package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.PlanCobertura;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.util.List;
import java.util.Optional;

@RepositoryRestResource(exported = false)
public interface PlanCoberturaRepository extends JpaRepository<PlanCobertura, Integer> {

    List<PlanCobertura> findByPlanIdPlanAndActivoTrueOrderByIdCoberturaAsc(Integer planIdPlan);

    Optional<PlanCobertura> findByPlanIdPlanAndTipoAndActivoTrue(Integer planIdPlan, String tipo);
}
