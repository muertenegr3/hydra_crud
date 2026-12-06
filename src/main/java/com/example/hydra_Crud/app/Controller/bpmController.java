package com.example.hydra_Crud.app.Controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.example.hydra_Crud.app.Entity.Bpm;
import com.example.hydra_Crud.app.Entity.HistorialBpm;
import com.example.hydra_Crud.app.Repository.BpmRepository;
import com.example.hydra_Crud.app.Repository.HistorialBpmRepository;

@RestController
@RequestMapping("/api/bpm")
@CrossOrigin("*")
public class bpmController {

    private final BpmRepository bpmRepository;
    private final HistorialBpmRepository historialBpmRepository;

    public bpmController(
            BpmRepository bpmRepository,
            HistorialBpmRepository historialBpmRepository) {
        this.bpmRepository = bpmRepository;
        this.historialBpmRepository = historialBpmRepository;
    }

    /** Snapshot del BPM actual de un paciente. El run llega CIFRADO (igual que la columna). */
    @GetMapping("/{runP:.+}")
    public ResponseEntity<Bpm> obtenerBpmActual(@PathVariable String runP) {
        return bpmRepository.findById(runP.toLowerCase().trim())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Historial de BPM de un paciente, mas reciente primero.
     * Acepta paginacion y rango de fechas inclusivo (YYYY-MM-DD).
     */
    @GetMapping("/{runP:.+}/historial")
    public ResponseEntity<List<HistorialBpm>> obtenerHistorial(
            @PathVariable String runP,
            @RequestParam(defaultValue = "100") int limite,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {

        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La fecha 'desde' no puede ser mayor que 'hasta'");
        }

        int max = Math.max(1, Math.min(limite, 500));
        int numeroPagina = Math.max(0, pagina);
        Sort orden = Sort.by(
                Sort.Order.desc("fecha").nullsLast(),
                Sort.Order.desc("idHistorialBpm"));
        Pageable pageable = PageRequest.of(numeroPagina, max, orden);
        String runNormalizado = runP.toLowerCase().trim();

        Slice<HistorialBpm> resultado;
        if (desde == null && hasta == null) {
            resultado = historialBpmRepository.findByRunP(runNormalizado, pageable);
        } else if (desde == null) {
            resultado = historialBpmRepository.findByRunPAndFechaLessThanEqual(
                    runNormalizado, hasta.atTime(LocalTime.MAX), pageable);
        } else if (hasta == null) {
            resultado = historialBpmRepository.findByRunPAndFechaGreaterThanEqual(
                    runNormalizado, desde.atStartOfDay(), pageable);
        } else {
            resultado = historialBpmRepository.findByRunPAndFechaBetween(
                    runNormalizado,
                    desde.atStartOfDay(),
                    hasta.atTime(LocalTime.MAX),
                    pageable);
        }

        return ResponseEntity.ok(resultado.getContent());
    }
}
