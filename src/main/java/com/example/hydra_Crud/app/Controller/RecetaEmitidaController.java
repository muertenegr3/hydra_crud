package com.example.hydra_Crud.app.Controller;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.hydra_Crud.app.Service.RecetaEmitidaService;
import com.example.hydra_Crud.app.Service.RecetaEmitidaService.CambiarEstadoRequest;
import com.example.hydra_Crud.app.Service.RecetaEmitidaService.EmitirRequest;

@RestController
@RequestMapping("/api/recetas-emitidas")
@CrossOrigin("*")
public class RecetaEmitidaController {

    private final RecetaEmitidaService service;

    public RecetaEmitidaController(RecetaEmitidaService service) {
        this.service = service;
    }

    /** Emite una receta nueva, genera PDF + QR y envia el correo al paciente. */
    @PostMapping("/emitir")
    public ResponseEntity<?> emitir(@RequestBody EmitirRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(service.emitir(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "No se pudo emitir la receta: " + e.getMessage()));
        }
    }

    /**
     * Lista recetas. Filtros opcionales:
     *  - run: RUN en texto plano (se hashea antes de consultar)
     *  - estado: PENDIENTE | ENTREGADO | ENTREGADO_INCOMPLETO | RECHAZADO
     */
    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listar(
            @RequestParam(required = false) String run,
            @RequestParam(required = false) String estado) {
        return ResponseEntity.ok(service.listar(run, estado));
    }

    /** Vista publica que se abre al escanear el QR (no requiere autenticacion). */
    @GetMapping("/token/{token}")
    public ResponseEntity<?> porToken(@PathVariable String token) {
        try {
            return ResponseEntity.ok(service.obtenerPorToken(token));
        } catch (NoSuchElementException | IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Receta no encontrada o enlace invalido"));
        }
    }

    /**
     * Cambia el estado de una receta pendiente o aprobada.
     * Body: { "estado": "APROBADO|ENTREGADO|ENTREGADO_INCOMPLETO|RECHAZADO",
     *         "motivo": "obligatorio para entrega incompleta y rechazo",
     *         "autorizador": "nombre de quien aprueba, entrega o rechaza" }
     */
    @PatchMapping("/{id}/estado")
    public ResponseEntity<?> cambiarEstado(@PathVariable Long id,
                                           @RequestBody CambiarEstadoRequest request) {
        try {
            return ResponseEntity.ok(service.cambiarEstado(
                    id, request.estado, request.motivo, request.autorizador));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "No se pudo actualizar la receta: " + e.getMessage()));
        }
    }
}
