package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Entity.EventoPaypal;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Repository.EstadoPagoRepository;
import com.example.hydra_Crud.app.Repository.EventoPaypalRepository;
import com.example.hydra_Crud.app.Repository.FamiliarPacienteRepository;
import com.example.hydra_Crud.app.Repository.MetodoPagoRepository;
import com.example.hydra_Crud.app.Repository.PagoRepository;
import com.example.hydra_Crud.app.Repository.PlanRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PayPalServiceWebhookTest {

    private PayPalClient paypalClient;
    private SuscripcionRepository suscripcionRepository;
    private EventoPaypalRepository eventoPaypalRepository;
    private PayPalService service;

    @BeforeEach
    void setUp() {
        paypalClient = mock(PayPalClient.class);
        suscripcionRepository = mock(SuscripcionRepository.class);
        eventoPaypalRepository = mock(EventoPaypalRepository.class);
        service = new PayPalService(
                paypalClient,
                new ObjectMapper(),
                mock(PlanRepository.class),
                suscripcionRepository,
                mock(PagoRepository.class),
                mock(MetodoPagoRepository.class),
                mock(EstadoPagoRepository.class),
                mock(FamiliarPacienteRepository.class),
                eventoPaypalRepository,
                "https://example.invalid");
    }

    @Test
    void paymentFailedSincronizaEstadoEIncrementaIntentos() throws Exception {
        Suscripcion suscripcion = new Suscripcion();
        suscripcion.setIdSuscripcion(7);
        suscripcion.setPaypalSubscriptionId("I-TEST");
        suscripcion.setEstado("ACTIVA");
        suscripcion.setIntentosFallidos(0);

        when(paypalClient.habilitado()).thenReturn(true);
        when(paypalClient.webhookConfigurado()).thenReturn(true);
        when(paypalClient.verificarWebhook(anyString(), anyString(), anyString(), anyString(),
                anyString(), any(JsonNode.class))).thenReturn(true);
        when(eventoPaypalRepository.findByPaypalEventId("WH-FAILED-1")).thenReturn(Optional.empty());
        when(eventoPaypalRepository.save(any(EventoPaypal.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(suscripcionRepository.findByPaypalSubscriptionId("I-TEST"))
                .thenReturn(Optional.of(suscripcion));
        when(paypalClient.obtenerSuscripcion("I-TEST"))
                .thenReturn(new ObjectMapper().readTree("{\"id\":\"I-TEST\",\"status\":\"SUSPENDED\"}"));
        when(suscripcionRepository.save(any(Suscripcion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String cuerpo = "{\"id\":\"WH-FAILED-1\",\"event_type\":\"BILLING.SUBSCRIPTION.PAYMENT.FAILED\","
                + "\"resource\":{\"id\":\"I-TEST\"}}";

        service.procesarWebhook("tx", "2026-12-06T00:00:00Z", "https://example.com/cert.pem",
                "SHA256withRSA", "sig", cuerpo);

        assertEquals("SUSPENDIDA", suscripcion.getEstado());
        assertEquals(Integer.valueOf(1), suscripcion.getIntentosFallidos());

        ArgumentCaptor<EventoPaypal> captor = ArgumentCaptor.forClass(EventoPaypal.class);
        verify(eventoPaypalRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        List<EventoPaypal> guardados = captor.getAllValues();
        assertTrue(Boolean.TRUE.equals(guardados.get(guardados.size() - 1).getProcesado()));
    }
}
