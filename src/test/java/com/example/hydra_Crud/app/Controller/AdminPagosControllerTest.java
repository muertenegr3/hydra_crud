package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Dto.PagoResponse;
import com.example.hydra_Crud.app.Entity.EstadoPago;
import com.example.hydra_Crud.app.Entity.Pago;
import com.example.hydra_Crud.app.Repository.EstadoPagoRepository;
import com.example.hydra_Crud.app.Repository.PagoRepository;
import com.example.hydra_Crud.app.Repository.PlanRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminPagosControllerTest {

    @Test
    void listarPagosFiltraPorGatewayYTraduceEstado() {
        PagoRepository pagoRepository = mock(PagoRepository.class);
        EstadoPagoRepository estadoRepository = mock(EstadoPagoRepository.class);

        Pago pago = new Pago();
        pago.setIdPago(11);
        pago.setMonto(new BigDecimal("19.99"));
        pago.setFecha(LocalDate.of(2026, 12, 6));
        pago.setPacienteRunP("runpaciente123");
        pago.setMetodoPagoIdMetodo(2);
        pago.setEstadoPagoIdEstado(2);
        pago.setMoneda("USD");
        pago.setGateway("PAYPAL");
        pago.setTipo("UNICO");
        pago.setReferencia("Orden PayPal ABC");

        EstadoPago aprobado = new EstadoPago();
        aprobado.setIdEstado(2);
        aprobado.setDescripcion("APROBADO");

        when(pagoRepository.findByGatewayIgnoreCaseOrderByCreadoEnDesc("PAYPAL"))
                .thenReturn(List.of(pago));
        when(estadoRepository.findById(2)).thenReturn(Optional.of(aprobado));

        AdminPagosController controller = new AdminPagosController(
                pagoRepository,
                mock(SuscripcionRepository.class),
                estadoRepository,
                mock(PlanRepository.class));

        List<PagoResponse> respuesta = controller.listarPagos("PAYPAL", null, null);

        assertEquals(1, respuesta.size());
        assertEquals(Integer.valueOf(11), respuesta.get(0).idPago());
        assertEquals("APROBADO", respuesta.get(0).estado());
        assertEquals("PAYPAL", respuesta.get(0).gateway());
        assertTrue(respuesta.get(0).monto().compareTo(new BigDecimal("19.99")) == 0);
    }
}
