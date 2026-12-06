package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Entity.HistorialBpm;
import com.example.hydra_Crud.app.Repository.BpmRepository;
import com.example.hydra_Crud.app.Repository.HistorialBpmRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BpmControllerTest {

    private BpmRepository bpmRepository;
    private HistorialBpmRepository historialRepository;
    private bpmController controller;

    @BeforeEach
    void setUp() {
        bpmRepository = mock(BpmRepository.class);
        historialRepository = mock(HistorialBpmRepository.class);
        controller = new bpmController(bpmRepository, historialRepository);
    }

    @Test
    void paginaYFiltraPorRangoDeFechas() {
        LocalDate desde = LocalDate.of(2026, 11, 1);
        LocalDate hasta = LocalDate.of(2026, 11, 2);
        HistorialBpm item = item(1L, LocalDateTime.of(2026, 11, 1, 10, 30));

        when(historialRepository.findByRunPAndFechaBetween(
                eq("run"),
                eq(desde.atStartOfDay()),
                eq(hasta.atTime(LocalTime.MAX)),
                any(Pageable.class)))
                .thenReturn(new SliceImpl<>(List.of(item), PageRequest.of(0, 500), false));

        ResponseEntity<List<HistorialBpm>> response =
                controller.obtenerHistorial(" RUN ", 500, 0, desde, hasta);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(List.of(item), response.getBody());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(historialRepository).findByRunPAndFechaBetween(
                eq("run"),
                eq(desde.atStartOfDay()),
                eq(hasta.atTime(LocalTime.MAX)),
                captor.capture());

        Pageable pageable = captor.getValue();
        assertEquals(0, pageable.getPageNumber());
        assertEquals(500, pageable.getPageSize());
        assertNotNull(pageable.getSort().getOrderFor("fecha"));
        assertEquals(Sort.Direction.DESC, pageable.getSort().getOrderFor("fecha").getDirection());
        assertNotNull(pageable.getSort().getOrderFor("idHistorialBpm"));
        assertEquals(Sort.Direction.DESC, pageable.getSort().getOrderFor("idHistorialBpm").getDirection());
    }

    @Test
    void sinFechasUsaConsultaPorPacienteYNormalizaPaginaYLimite() {
        when(historialRepository.findByRunP(eq("run"), any(Pageable.class)))
                .thenReturn(new SliceImpl<>(List.of(), PageRequest.of(0, 500), false));

        controller.obtenerHistorial("RUN", 1000, -3, null, null);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(historialRepository).findByRunP(eq("run"), captor.capture());

        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(500, captor.getValue().getPageSize());
    }

    @Test
    void soloDesdeUsaMayorIgual() {
        LocalDate desde = LocalDate.of(2026, 11, 1);
        when(historialRepository.findByRunPAndFechaGreaterThanEqual(
                eq("run"), eq(desde.atStartOfDay()), any(Pageable.class)))
                .thenReturn(new SliceImpl<>(List.of(), PageRequest.of(0, 100), false));

        controller.obtenerHistorial("RUN", 100, 0, desde, null);

        verify(historialRepository).findByRunPAndFechaGreaterThanEqual(
                eq("run"), eq(desde.atStartOfDay()), any(Pageable.class));
    }

    @Test
    void rangoInvalidoDevuelve400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> controller.obtenerHistorial(
                        "RUN",
                        100,
                        0,
                        LocalDate.of(2026, 11, 2),
                        LocalDate.of(2026, 11, 1)));

        assertEquals(400, ex.getStatusCode().value());
        verifyNoInteractions(historialRepository);
    }

    private HistorialBpm item(Long id, LocalDateTime fecha) {
        HistorialBpm item = new HistorialBpm();
        item.setIdHistorialBpm(id);
        item.setRunP("run");
        item.setValorBpm(72);
        item.setSpo2(98);
        item.setFecha(fecha);
        return item;
    }
}
