package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.Pago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.util.List;
import java.util.Optional;

@RepositoryRestResource(exported = false)
public interface PagoRepository extends JpaRepository<Pago, Integer> {

    List<Pago> findByPacienteRunPOrderByCreadoEnDesc(String pacienteRunP);

    Optional<Pago> findFirstByPaypalOrderId(String paypalOrderId);

    Optional<Pago> findFirstByReferencia(String referencia);

    boolean existsByReferencia(String referencia);

    List<Pago> findAllByOrderByCreadoEnDesc();

    List<Pago> findByGatewayIgnoreCaseOrderByCreadoEnDesc(String gateway);

    List<Pago> findByEstadoPagoIdEstadoOrderByCreadoEnDesc(Integer estadoPagoIdEstado);

    List<Pago> findByGatewayIgnoreCaseAndEstadoPagoIdEstadoOrderByCreadoEnDesc(
            String gateway, Integer estadoPagoIdEstado);
}
