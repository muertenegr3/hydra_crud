package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.Siniestro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.util.List;

@RepositoryRestResource(exported = false)
public interface SiniestroRepository extends JpaRepository<Siniestro, Integer> {

    List<Siniestro> findByPacienteRunPOrderByCreadoEnDesc(String pacienteRunP);

    List<Siniestro> findByEstadoOrderByCreadoEnAsc(String estado);

    List<Siniestro> findAllByOrderByCreadoEnDesc();
}
