package com.example.hydra_Crud.app.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.hydra_Crud.app.Entity.RecetaEmitida;

@Repository
public interface RecetaEmitidaRepository extends JpaRepository<RecetaEmitida, Long> {

    Optional<RecetaEmitida> findByToken(String token);

    List<RecetaEmitida> findByPacienteRunHashOrderByCreadoEnDesc(String pacienteRunHash);

    List<RecetaEmitida> findByEstadoOrderByCreadoEnAsc(String estado);

    List<RecetaEmitida> findAllByOrderByCreadoEnDesc();
}
