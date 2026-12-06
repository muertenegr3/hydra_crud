package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Entity.HistorialBpm;
import com.example.hydra_Crud.app.Entity.HistorialGeolocalizacion;
import com.example.hydra_Crud.app.Repository.HistorialBpmRepository;
import com.example.hydra_Crud.app.Repository.HistorialGeolocalizacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PurgaServiceTest {

    private HistorialBpmRepository bpmRepo;
    private HistorialGeolocalizacionRepository geoRepo;
    private PurgaBackupService backupService;
    private PurgaService service;

    @BeforeEach
    void setUp() {
        bpmRepo = mock(HistorialBpmRepository.class);
        geoRepo = mock(HistorialGeolocalizacionRepository.class);
        backupService = mock(PurgaBackupService.class);
        service = new PurgaService(bpmRepo, geoRepo, backupService);
    }

    @Test
    void dryRunNoEscribeNiBorra() {
        when(bpmRepo.findAll()).thenReturn(List.of(bpm(1L)));
        when(geoRepo.findAll()).thenReturn(List.of(geo(2L)));

        Map<String, Object> resultado = service.ejecutar(true, false);

        assertEquals(true, resultado.get("dryRun"));
        assertEquals(0, resultado.get("eliminados"));
        verifyNoInteractions(backupService);
        verify(bpmRepo, never()).deleteAllByIdInBatch(any());
        verify(geoRepo, never()).deleteAllByIdInBatch(any());
    }

    @Test
    void purgaRealSinConfirmarNoTocaNada() {
        assertThrows(IllegalArgumentException.class, () -> service.ejecutar(false, false));

        verifyNoInteractions(bpmRepo, geoRepo, backupService);
    }

    @Test
    void purgaRealRespaldaAntesDeBorrar() {
        when(bpmRepo.findAll()).thenReturn(List.of(bpm(1L)));
        when(geoRepo.findAll()).thenReturn(List.of(geo(2L)));
        when(bpmRepo.count()).thenReturn(0L);
        when(geoRepo.count()).thenReturn(0L);
        when(backupService.archivar(anyString(), any(byte[].class)))
                .thenReturn(new PurgaBackupService.Backup("historiales/purga/x.json", "abc", 10));

        Map<String, Object> resultado = service.ejecutar(false, true);

        assertEquals(2, resultado.get("eliminados"));
        verify(backupService, times(3)).archivar(anyString(), any(byte[].class));

        InOrder orden = inOrder(backupService, bpmRepo);
        orden.verify(backupService, times(3)).archivar(anyString(), any(byte[].class));
        orden.verify(bpmRepo).deleteAllByIdInBatch(any());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<Long>> bpmIds = ArgumentCaptor.forClass(Iterable.class);
        verify(bpmRepo).deleteAllByIdInBatch(bpmIds.capture());
        assertEquals(List.of(1L), bpmIds.getValue());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<Long>> geoIds = ArgumentCaptor.forClass(Iterable.class);
        verify(geoRepo).deleteAllByIdInBatch(geoIds.capture());
        assertEquals(List.of(2L), geoIds.getValue());
    }

    @Test
    void siFallaElBackupNoBorra() {
        when(bpmRepo.findAll()).thenReturn(List.of(bpm(1L)));
        when(geoRepo.findAll()).thenReturn(List.of(geo(2L)));
        when(backupService.archivar(anyString(), any(byte[].class)))
                .thenThrow(new IllegalStateException("S3 caido"));

        assertThrows(IllegalStateException.class, () -> service.ejecutar(false, true));

        verify(bpmRepo, never()).deleteAllByIdInBatch(any());
        verify(geoRepo, never()).deleteAllByIdInBatch(any());
    }

    private HistorialBpm bpm(Long id) {
        HistorialBpm item = new HistorialBpm();
        item.setIdHistorialBpm(id);
        item.setRunP("run");
        item.setValorBpm(72);
        item.setSpo2(98);
        item.setFecha(LocalDateTime.of(2026, 10, 26, 10, 0));
        return item;
    }

    private HistorialGeolocalizacion geo(Long id) {
        HistorialGeolocalizacion item = new HistorialGeolocalizacion();
        item.setId(id);
        item.setRunP("run");
        item.setFecha(LocalDateTime.of(2026, 10, 26, 10, 0));
        item.setHora(LocalTime.of(10, 0));
        item.setLatitud(-33.45);
        item.setLongitud(-70.66);
        return item;
    }
}
