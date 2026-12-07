package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.Plan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.util.List;
import java.util.Optional;

@RepositoryRestResource(exported = false)
public interface PlanRepository extends JpaRepository<Plan, Integer> {

    List<Plan> findByActivoTrueOrderByOrdenAsc();

    Optional<Plan> findByCodigo(String codigo);
}
