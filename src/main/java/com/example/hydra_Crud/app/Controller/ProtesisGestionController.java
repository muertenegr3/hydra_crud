package com.example.hydra_Crud.app.Controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.hydra_Crud.app.Service.ProtesisGestionService;
import com.example.hydra_Crud.app.Service.ProtesisGestionService.CrearSolicitudRequest;

@RestController
@RequestMapping("/api/protesis-gestion")
@CrossOrigin("*")
public class ProtesisGestionController {

    private final ProtesisGestionService service;

    public ProtesisGestionController(ProtesisGestionService service) {
        this.service = service;
    }

    @GetMapping("/catalogo")
    public ResponseEntity<List<Map<String, Object>>> catalogo() {
        return ResponseEntity.ok(service.listarCatalogo());
    }

    @GetMapping("/pendientes")
    public ResponseEntity<List<Map<String, Object>>> pendientes() {
        return ResponseEntity.ok(service.listarPendientes());
    }

    @GetMapping("/paciente/{runP}")
    public ResponseEntity<?> porPaciente(@PathVariable String runP) {
        try {
            return ResponseEntity.ok(service.listarPorPaciente(runP));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/solicitudes")
    public ResponseEntity<?> crear(@RequestBody CrearSolicitudRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(service.crearSolicitud(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "No se pudo crear la solicitud: " + e.getMessage()));
        }
    }

    @PostMapping("/solicitudes/{id}/aprobar")
    public ResponseEntity<?> aprobar(@PathVariable Integer id) {
        try {
            return ResponseEntity.ok(service.aprobar(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "No se pudo aprobar la solicitud: " + e.getMessage()));
        }
    }

    @PostMapping("/solicitudes/{id}/rechazar")
    public ResponseEntity<?> rechazar(@PathVariable Integer id) {
        try {
            service.rechazar(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "No se pudo rechazar la solicitud: " + e.getMessage()));
        }
    }
}
