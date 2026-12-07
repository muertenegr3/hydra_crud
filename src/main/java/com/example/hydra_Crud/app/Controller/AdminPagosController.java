package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Dto.PagoResponse;
import com.example.hydra_Crud.app.Dto.SuscripcionResponse;
import com.example.hydra_Crud.app.Entity.EstadoPago;
import com.example.hydra_Crud.app.Entity.Pago;
import com.example.hydra_Crud.app.Entity.Plan;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Repository.EstadoPagoRepository;
import com.example.hydra_Crud.app.Repository.PagoRepository;
import com.example.hydra_Crud.app.Repository.PlanRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin("*")
public class AdminPagosController {

    private final PagoRepository pagoRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final EstadoPagoRepository estadoPagoRepository;
    private final PlanRepository planRepository;

    public AdminPagosController(PagoRepository pagoRepository,
            SuscripcionRepository suscripcionRepository,
            EstadoPagoRepository estadoPagoRepository,
            PlanRepository planRepository) {
        this.pagoRepository = pagoRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.estadoPagoRepository = estadoPagoRepository;
        this.planRepository = planRepository;
    }

    @GetMapping("/pagos")
    public List<PagoResponse> listarPagos(
            @RequestParam(required = false) String gateway,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) Integer estadoPagoIdEstado) {
        List<Pago> pagos;
        boolean hayGateway = gateway != null && !gateway.isBlank();
        if (hayGateway && estadoPagoIdEstado != null) {
            pagos = pagoRepository.findByGatewayIgnoreCaseAndEstadoPagoIdEstadoOrderByCreadoEnDesc(
                    gateway.trim(), estadoPagoIdEstado);
        } else if (hayGateway) {
            pagos = pagoRepository.findByGatewayIgnoreCaseOrderByCreadoEnDesc(gateway.trim());
        } else if (estadoPagoIdEstado != null) {
            pagos = pagoRepository.findByEstadoPagoIdEstadoOrderByCreadoEnDesc(estadoPagoIdEstado);
        } else {
            pagos = pagoRepository.findAllByOrderByCreadoEnDesc();
        }
        return pagos.stream()
                .filter(pago -> tipo == null || tipo.isBlank()
                        || tipo.trim().equalsIgnoreCase(pago.getTipo()))
                .map(this::aPagoResponse)
                .toList();
    }

    @GetMapping("/suscripciones")
    public List<SuscripcionResponse> listarSuscripciones(
            @RequestParam(required = false) String gateway,
            @RequestParam(required = false) String estado) {
        boolean hayGateway = gateway != null && !gateway.isBlank();
        boolean hayEstado = estado != null && !estado.isBlank();
        List<Suscripcion> suscripciones;
        if (hayGateway && hayEstado) {
            suscripciones = suscripcionRepository
                    .findByGatewayIgnoreCaseAndEstadoOrderByCreadoEnDesc(
                            gateway.trim(), estado.trim().toUpperCase());
        } else if (hayGateway) {
            suscripciones = suscripcionRepository
                    .findByGatewayIgnoreCaseOrderByCreadoEnDesc(gateway.trim());
        } else if (hayEstado) {
            suscripciones = suscripcionRepository
                    .findByEstadoOrderByCreadoEnDesc(estado.trim().toUpperCase());
        } else {
            suscripciones = suscripcionRepository.findAllByOrderByCreadoEnDesc();
        }
        return suscripciones.stream().map(this::aSuscripcionResponse).toList();
    }

    private PagoResponse aPagoResponse(Pago pago) {
        String estado = pago.getEstadoPagoIdEstado() != null
                ? estadoPagoRepository.findById(pago.getEstadoPagoIdEstado())
                        .map(EstadoPago::getDescripcion)
                        .orElse(null)
                : null;
        return new PagoResponse(
                pago.getIdPago(),
                pago.getMonto(),
                pago.getMoneda(),
                pago.getFecha(),
                pago.getGateway(),
                pago.getTipo(),
                estado,
                pago.getReferencia(),
                pago.getPaypalOrderId(),
                pago.getPaypalCaptureId());
    }

    private SuscripcionResponse aSuscripcionResponse(Suscripcion suscripcion) {
        Plan plan = suscripcion.getPlanIdPlan() != null
                ? planRepository.findById(suscripcion.getPlanIdPlan()).orElse(null)
                : null;
        return new SuscripcionResponse(
                suscripcion.getIdSuscripcion(),
                plan != null ? plan.getCodigo() : null,
                plan != null ? plan.getNombre() : null,
                suscripcion.getCiclo(),
                suscripcion.getGateway(),
                suscripcion.getMoneda(),
                suscripcion.getEstado(),
                suscripcion.getTarjetaTipo(),
                suscripcion.getTarjetaUltimos4(),
                suscripcion.getPaypalSubscriptionId(),
                suscripcion.getFechaInicio(),
                suscripcion.getProximoCobro(),
                suscripcion.getFechaCancelacion());
    }
}
