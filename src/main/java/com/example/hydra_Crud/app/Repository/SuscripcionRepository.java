package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.Suscripcion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@RepositoryRestResource(exported = false)
public interface SuscripcionRepository extends JpaRepository<Suscripcion, Integer> {

    List<Suscripcion> findByPacienteRunPOrderByCreadoEnDesc(String pacienteRunP);

    Optional<Suscripcion> findFirstByPacienteRunPAndEstadoInOrderByCreadoEnDesc(
            String pacienteRunP, Collection<String> estados);

    List<Suscripcion> findByEstadoAndProximoCobroLessThanEqualOrderByProximoCobroAsc(
            String estado, LocalDate fecha);

    boolean existsByPacienteRunPAndEstadoIn(String pacienteRunP, Collection<String> estados);

    Optional<Suscripcion> findByPaypalSubscriptionId(String paypalSubscriptionId);

    List<Suscripcion> findAllByOrderByCreadoEnDesc();

    List<Suscripcion> findByGatewayIgnoreCaseOrderByCreadoEnDesc(String gateway);

    List<Suscripcion> findByEstadoOrderByCreadoEnDesc(String estado);

    List<Suscripcion> findByGatewayIgnoreCaseAndEstadoOrderByCreadoEnDesc(String gateway, String estado);
}
