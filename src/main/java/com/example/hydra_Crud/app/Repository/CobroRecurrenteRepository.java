package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.CobroRecurrente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.util.List;

@RepositoryRestResource(exported = false)
public interface CobroRecurrenteRepository extends JpaRepository<CobroRecurrente, Integer> {

    List<CobroRecurrente> findBySuscripcionIdOrderByFechaIntentoDesc(Integer suscripcionId);

    boolean existsByBuyOrder(String buyOrder);
}
