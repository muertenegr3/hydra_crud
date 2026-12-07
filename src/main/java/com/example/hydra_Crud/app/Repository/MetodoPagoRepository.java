package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.MetodoPago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.util.Optional;

@RepositoryRestResource(path = "metodos-pago")
public interface MetodoPagoRepository extends JpaRepository<MetodoPago, Integer> {

    Optional<MetodoPago> findByDescripcionIgnoreCase(String descripcion);
}
