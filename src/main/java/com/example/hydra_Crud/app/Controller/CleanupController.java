package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Service.CleanupService;
import com.example.hydra_Crud.app.Service.PurgaService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/cleanup")
@CrossOrigin("*")
public class CleanupController {

    private final CleanupService cleanupService;
    private final PurgaService purgaService;

    @Value("${hydra.limpieza.token:}")
    private String cleanupToken;

    public CleanupController(CleanupService cleanupService, PurgaService purgaService) {
        this.cleanupService = cleanupService;
        this.purgaService = purgaService;
    }

    @PostMapping("/ejecutar")
    public ResponseEntity<?> ejecutar(
            @RequestHeader(value = "X-Cleanup-Token", required = false) String token,
            @RequestParam(required = false) Integer diasRetencion,
            @RequestParam(defaultValue = "true") boolean dryRun) {

        if (cleanupToken == null || cleanupToken.isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Cleanup token no configurado en el servidor"));
        }
        if (token == null || !cleanupToken.equals(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Token inv?lido"));
        }

        Map<String, Object> resultado = cleanupService.ejecutarManual(diasRetencion, dryRun);
        return ResponseEntity.ok(resultado);
    }

    @PostMapping("/purgar")
    public ResponseEntity<?> purgar(
            @RequestHeader(value = "X-Cleanup-Token", required = false) String token,
            @RequestParam(defaultValue = "true") boolean dryRun,
            @RequestParam(defaultValue = "false") boolean confirmar) {

        if (cleanupToken == null || cleanupToken.isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Cleanup token no configurado en el servidor"));
        }
        if (token == null || !cleanupToken.equals(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Token invalido"));
        }
        if (!dryRun && !confirmar) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "La purga real requiere confirmar=true"));
        }

        try {
            return ResponseEntity.ok(purgaService.ejecutar(dryRun, confirmar));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Error en la purga: " + e.getMessage()));
        }
    }
}
