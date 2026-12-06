package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Service.CleanupService;
import com.example.hydra_Crud.app.Service.PurgaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CleanupControllerTest {

    private CleanupService cleanupService;
    private PurgaService purgaService;
    private CleanupController controller;

    @BeforeEach
    void setUp() {
        cleanupService = mock(CleanupService.class);
        purgaService = mock(PurgaService.class);
        controller = new CleanupController(cleanupService, purgaService);
        ReflectionTestUtils.setField(controller, "cleanupToken", "secreto");
    }

    @Test
    void sinTokenNoPurga() {
        ResponseEntity<?> response = controller.purgar(null, true, false);

        assertEquals(403, response.getStatusCode().value());
        verifyNoInteractions(purgaService);
    }

    @Test
    void sinTokenConfiguradoDevuelve503() {
        ReflectionTestUtils.setField(controller, "cleanupToken", " ");

        ResponseEntity<?> response = controller.purgar("secreto", true, false);

        assertEquals(503, response.getStatusCode().value());
        verifyNoInteractions(purgaService);
    }

    @Test
    void purgaRealSinConfirmarDevuelve400() {
        ResponseEntity<?> response = controller.purgar("secreto", false, false);

        assertEquals(400, response.getStatusCode().value());
        verifyNoInteractions(purgaService);
    }

    @Test
    void dryRunConTokenEjecutaPurga() {
        when(purgaService.ejecutar(true, false)).thenReturn(Map.of("dryRun", true));

        ResponseEntity<?> response = controller.purgar("secreto", true, false);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(Map.of("dryRun", true), response.getBody());
        verify(purgaService).ejecutar(true, false);
    }
}
