package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.EventoPaypal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.util.Optional;

@RepositoryRestResource(exported = false)
public interface EventoPaypalRepository extends JpaRepository<EventoPaypal, Integer> {

    Optional<EventoPaypal> findByPaypalEventId(String paypalEventId);

    boolean existsByPaypalEventId(String paypalEventId);
}
