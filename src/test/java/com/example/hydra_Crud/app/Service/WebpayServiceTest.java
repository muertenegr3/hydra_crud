package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.FinalizarInscripcionWebpayRequest;
import com.example.hydra_Crud.app.Dto.WebpayCobroResponse;
import com.example.hydra_Crud.app.Entity.CobroRecurrente;
import com.example.hydra_Crud.app.Entity.EstadoPago;
import com.example.hydra_Crud.app.Entity.MetodoPago;
import com.example.hydra_Crud.app.Entity.Pago;
import com.example.hydra_Crud.app.Entity.Plan;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Repository.CobroRecurrenteRepository;
import com.example.hydra_Crud.app.Repository.EstadoPagoRepository;
import com.example.hydra_Crud.app.Repository.FamiliarPacienteRepository;
import com.example.hydra_Crud.app.Repository.MetodoPagoRepository;
import com.example.hydra_Crud.app.Repository.PagoRepository;
import com.example.hydra_Crud.app.Repository.PlanRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebpayServiceTest {

    private WebpayClient webpayClient;
    private PlanRepository planRepository;
    private SuscripcionRepository suscripcionRepository;
    private PagoRepository pagoRepository;
    private CobroRecurrenteRepository cobroRepository;
    private EstadoPagoRepository estadoRepository;
    private PagoNotificacionService pagoNotificacionService;
    private WebpayService service;

    @BeforeEach
    void setUp() {
        webpayClient = mock(WebpayClient.class);
        planRepository = mock(PlanRepository.class);
        suscripcionRepository = mock(SuscripcionRepository.class);
        pagoRepository = mock(PagoRepository.class);
        cobroRepository = mock(CobroRecurrenteRepository.class);
        MetodoPagoRepository metodoRepository = mock(MetodoPagoRepository.class);
        estadoRepository = mock(EstadoPagoRepository.class);
        pagoNotificacionService = mock(PagoNotificacionService.class);

        service = new WebpayService(
                webpayClient,
                mock(PayPalClient.class),
                planRepository,
                suscripcionRepository,
                pagoRepository,
                cobroRepository,
                metodoRepository,
                estadoRepository,
                mock(FamiliarPacienteRepository.class),
                pagoNotificacionService,
                "https://example.invalid");

        MetodoPago metodo = new MetodoPago();
        metodo.setIdMetodo(3);
        metodo.setDescripcion("WEBPAY");
        when(metodoRepository.findByDescripcionIgnoreCase("WEBPAY")).thenReturn(Optional.of(metodo));

        EstadoPago aprobado = new EstadoPago();
        aprobado.setIdEstado(2);
        aprobado.setDescripcion("APROBADO");
        when(estadoRepository.findByDescripcionIgnoreCase("APROBADO")).thenReturn(Optional.of(aprobado));

        EstadoPago rechazado = new EstadoPago();
        rechazado.setIdEstado(3);
        rechazado.setDescripcion("RECHAZADO");
        when(estadoRepository.findByDescripcionIgnoreCase("RECHAZADO")).thenReturn(Optional.of(rechazado));

        when(cobroRepository.findBySuscripcionIdOrderByFechaIntentoDesc(10)).thenReturn(List.of());
        when(cobroRepository.save(any(CobroRecurrente.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(suscripcionRepository.save(any(Suscripcion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(suscripcionRepository.saveAndFlush(any(Suscripcion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(pagoRepository.save(any(Pago.class))).thenAnswer(invocation -> {
            Pago pago = invocation.getArgument(0);
            pago.setIdPago(99);
            return pago;
        });
    }

    @Test
    void finalizarInscripcionApruebaPrimerCobro() throws Exception {
        Plan plan = new Plan();
        plan.setIdPlan(1);
        plan.setCodigo("ESENCIAL");
        plan.setNombre("Esencial");
        plan.setPrecioClpMensual(9900);
        plan.setPrecioClpAnual(99000);
        plan.setActivo(true);
        when(planRepository.findById(1)).thenReturn(Optional.of(plan));

        Suscripcion suscripcion = new Suscripcion();
        suscripcion.setIdSuscripcion(10);
        suscripcion.setPacienteRunP("runpaciente123");
        suscripcion.setPlanIdPlan(1);
        suscripcion.setCiclo("MENSUAL");
        suscripcion.setGateway("WEBPAY");
        suscripcion.setMoneda("CLP");
        suscripcion.setEstado("PENDIENTE");
        suscripcion.setInscripcionEstado("PENDIENTE");
        suscripcion.setTbkUsername("hydra_abc123");
        suscripcion.setIntentosFallidos(0);
        when(suscripcionRepository.findById(10)).thenReturn(Optional.of(suscripcion));

        when(webpayClient.habilitado()).thenReturn(true);
        when(webpayClient.finalizarInscripcion("TOKEN123")).thenReturn(new ObjectMapper().readTree(
                "{\"response_code\":0,\"tbk_user\":\"TBKUSER123\",\"card_type\":\"VISA\","
                        + "\"card_number\":\"1234\",\"authorization_code\":\"654321\"}"));
        when(webpayClient.cobrar(anyString(), anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(new ObjectMapper().readTree(
                        "{\"response_code\":0,\"details\":[{\"response_code\":0,"
                                + "\"commerce_code\":\"597055555542\",\"buy_order\":\"child\","
                                + "\"amount\":9900,\"authorization_code\":\"654321\"}]}"));

        AuthUser usuario = new AuthUser("runpaciente123", "PACIENTE", "runpaciente123", "Test");
        WebpayCobroResponse respuesta = service.finalizarInscripcion(usuario,
                new FinalizarInscripcionWebpayRequest(10, "TOKEN123", null));

        assertEquals("ACTIVA", respuesta.estado());
        assertEquals("ACTIVA", respuesta.inscripcionEstado());
        assertEquals(Integer.valueOf(99), respuesta.idPago());
        assertEquals(Integer.valueOf(0), respuesta.responseCode());
        assertEquals("1234", respuesta.tarjetaUltimos4());
        assertNotNull(respuesta.proximoCobro());
        assertEquals("ACTIVA", suscripcion.getEstado());
        assertEquals("TBKUSER123", suscripcion.getTbkUser());

        ArgumentCaptor<Pago> pagoCaptor = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pagoCaptor.capture());
        Pago pago = pagoCaptor.getValue();
        assertEquals("WEBPAY", pago.getGateway());
        assertEquals("CLP", pago.getMoneda());
        assertEquals(new BigDecimal("9900"), pago.getMonto());
        assertEquals("654321", pago.getTbkAuthorizationCode());
        assertEquals(Integer.valueOf(0), pago.getTbkResponseCode());

        ArgumentCaptor<CobroRecurrente> cobroCaptor = ArgumentCaptor.forClass(CobroRecurrente.class);
        verify(cobroRepository).save(cobroCaptor.capture());
        CobroRecurrente cobro = cobroCaptor.getValue();
        assertEquals("APROBADO", cobro.getEstado());
        assertEquals(Integer.valueOf(9900), cobro.getMontoClp());
        assertTrue(cobro.getBuyOrder().startsWith("H00000010"));
        assertTrue(cobro.getBuyOrder().length() <= 26);
    }

    @Test
    void cobroProgramadoRechazadoQuedaEnGracia() throws Exception {
        Suscripcion suscripcion = suscripcionProgramada(0);
        stubPlan();
        stubRechazoWebpay();

        service.cobrarPeriodoProgramado(suscripcion);

        assertEquals("ACTIVA", suscripcion.getEstado());
        assertEquals(Integer.valueOf(1), suscripcion.getIntentosFallidos());
        assertEquals(LocalDate.now().plusDays(2), suscripcion.getProximoCobro());
        verify(pagoNotificacionService).cobroFallido(suscripcion);
    }

    @Test
    void cobroProgramadoTercerRechazoSuspende() throws Exception {
        Suscripcion suscripcion = suscripcionProgramada(2);
        stubPlan();
        stubRechazoWebpay();
        when(cobroRepository.findBySuscripcionIdOrderByFechaIntentoDesc(10))
                .thenReturn(List.of(new CobroRecurrente(), new CobroRecurrente()));

        service.cobrarPeriodoProgramado(suscripcion);

        assertEquals("SUSPENDIDA", suscripcion.getEstado());
        assertEquals(Integer.valueOf(3), suscripcion.getIntentosFallidos());
        assertEquals(null, suscripcion.getProximoCobro());
        verify(pagoNotificacionService).suspendida(suscripcion);
    }

    private Suscripcion suscripcionProgramada(int intentos) {
        Suscripcion suscripcion = new Suscripcion();
        suscripcion.setIdSuscripcion(10);
        suscripcion.setPacienteRunP("runpaciente123");
        suscripcion.setPlanIdPlan(1);
        suscripcion.setCiclo("MENSUAL");
        suscripcion.setGateway("WEBPAY");
        suscripcion.setMoneda("CLP");
        suscripcion.setEstado("ACTIVA");
        suscripcion.setInscripcionEstado("ACTIVA");
        suscripcion.setTbkUsername("hydra_abc123");
        suscripcion.setTbkUser("TBKUSER123");
        suscripcion.setIntentosFallidos(intentos);
        suscripcion.setProximoCobro(LocalDate.now());
        return suscripcion;
    }

    private void stubPlan() {
        Plan plan = new Plan();
        plan.setIdPlan(1);
        plan.setCodigo("ESENCIAL");
        plan.setNombre("Esencial");
        plan.setPrecioClpMensual(9900);
        plan.setPrecioClpAnual(99000);
        plan.setActivo(true);
        when(planRepository.findById(1)).thenReturn(Optional.of(plan));
    }

    private void stubRechazoWebpay() throws Exception {
        when(webpayClient.habilitado()).thenReturn(true);
        when(webpayClient.cobrar(anyString(), anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(new ObjectMapper().readTree(
                        "{\"response_code\":-1,\"details\":[{\"response_code\":-1,"
                                + "\"commerce_code\":\"597055555542\",\"buy_order\":\"child\","
                                + "\"amount\":9900}]}"));
    }
}
