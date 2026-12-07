package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.SiniestroResponse;
import com.example.hydra_Crud.app.Entity.PlanCobertura;
import com.example.hydra_Crud.app.Entity.Siniestro;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Exception.ApiException;
import com.example.hydra_Crud.app.Repository.FamiliarPacienteRepository;
import com.example.hydra_Crud.app.Repository.PlanCoberturaRepository;
import com.example.hydra_Crud.app.Repository.SiniestroRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SiniestroServiceTest {

    private SiniestroRepository siniestroRepository;
    private SuscripcionRepository suscripcionRepository;
    private PlanCoberturaRepository planCoberturaRepository;
    private SiniestroStorageService storageService;
    private SiniestroService service;

    @BeforeEach
    void setUp() {
        siniestroRepository = mock(SiniestroRepository.class);
        suscripcionRepository = mock(SuscripcionRepository.class);
        planCoberturaRepository = mock(PlanCoberturaRepository.class);
        storageService = mock(SiniestroStorageService.class);
        service = new SiniestroService(
                siniestroRepository,
                suscripcionRepository,
                planCoberturaRepository,
                mock(FamiliarPacienteRepository.class),
                storageService);

        when(siniestroRepository.save(any(Siniestro.class))).thenAnswer(invocation -> {
            Siniestro siniestro = invocation.getArgument(0);
            siniestro.setIdSiniestro(5);
            return siniestro;
        });
        when(storageService.configurado()).thenReturn(true);
    }

    @Test
    void crearConPlanActivoGuardaImagenYDeducible() throws Exception {
        Suscripcion suscripcion = new Suscripcion();
        suscripcion.setIdSuscripcion(10);
        suscripcion.setPacienteRunP("runpaciente123");
        suscripcion.setPlanIdPlan(1);
        suscripcion.setEstado("ACTIVA");
        when(suscripcionRepository.findFirstByPacienteRunPAndEstadoInOrderByCreadoEnDesc(
                eq("runpaciente123"), anyCollection())).thenReturn(Optional.of(suscripcion));

        PlanCobertura cobertura = new PlanCobertura();
        cobertura.setPlanIdPlan(1);
        cobertura.setTipo("RUPTURA");
        cobertura.setDeducibleClp(25000);
        cobertura.setDeducibleUsd(new BigDecimal("25.00"));
        when(planCoberturaRepository.findByPlanIdPlanAndTipoAndActivoTrue(1, "RUPTURA"))
                .thenReturn(Optional.of(cobertura));

        MultipartFile foto = mock(MultipartFile.class);
        when(foto.isEmpty()).thenReturn(false);
        when(foto.getSize()).thenReturn(3L);
        when(foto.getContentType()).thenReturn("image/jpeg");
        when(foto.getOriginalFilename()).thenReturn("foto siniestro.jpg");
        when(foto.getBytes()).thenReturn(new byte[] {1, 2, 3});

        AuthUser usuario = new AuthUser("runpaciente123", "PACIENTE", "runpaciente123", "Test");
        SiniestroResponse respuesta = service.crear(usuario, null, "ruptura",
                "Se quebro la pieza", null, null, List.of(foto));

        assertEquals(Integer.valueOf(5), respuesta.idSiniestro());
        assertEquals("RUPTURA", respuesta.tipo());
        assertEquals("INGRESADO", respuesta.estado());
        assertEquals(Integer.valueOf(25000), respuesta.deducibleClp());
        assertEquals(1, respuesta.imagenes().size());
        assertTrue(respuesta.imagenes().get(0).contains("foto_siniestro.jpg"));
        verify(storageService).subir(anyString(), any(byte[].class), eq("image/jpeg"));
    }

    @Test
    void crearSinPlanActivoEsRechazado() {
        when(suscripcionRepository.findFirstByPacienteRunPAndEstadoInOrderByCreadoEnDesc(
                eq("runpaciente123"), anyCollection())).thenReturn(Optional.empty());

        AuthUser usuario = new AuthUser("runpaciente123", "PACIENTE", "runpaciente123", "Test");
        MultipartFile foto = mock(MultipartFile.class);
        when(foto.isEmpty()).thenReturn(false);
        when(foto.getSize()).thenReturn(3L);
        when(foto.getContentType()).thenReturn("image/jpeg");
        when(foto.getOriginalFilename()).thenReturn("foto.jpg");

        assertThrows(ApiException.class, () -> service.crear(usuario, null, "RUPTURA",
                "Se quebro la pieza", null, null, List.of(foto)));
        verify(storageService, never()).subir(anyString(), any(byte[].class), anyString());
    }
}
