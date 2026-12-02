package com.example.hydra_Crud.app.Service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Verifica que el snapshot del dashboard exista y cubra exactamente las filas
 * que el cleanup pretende borrar. Si algo no calza, el grupo paciente/día se
 * conserva y se informa el motivo.
 */
@Service
public class ReporteSnapshotValidator {

    private static final Logger log = LoggerFactory.getLogger(ReporteSnapshotValidator.class);

    private final ReporteSnapshotReader reader;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String prefijo;

    public ReporteSnapshotValidator(
            ReporteSnapshotReader reader,
            @Value("${hydra.reportes.prefix:reportes}") String prefijo) {
        this.reader = reader;
        this.prefijo = normalizarPrefijo(prefijo);
    }

    public ResultadoValidacion validar(
            LocalDate fecha,
            String runP,
            Set<Long> bpmIds,
            Set<Long> geoIds) {

        if (fecha == null) {
            return ResultadoValidacion.bloqueado("fecha nula", null);
        }
        if (runP == null || runP.isBlank()) {
            return ResultadoValidacion.bloqueado("runP nulo o vacío", null);
        }
        if (!reader.configurado()) {
            return ResultadoValidacion.bloqueado("Storage S3 no configurado", null);
        }

        String runHash = sha256(runP.trim());
        Set<Long> idsBpm = bpmIds == null ? Set.of() : bpmIds;
        Set<Long> idsGeo = geoIds == null ? Set.of() : geoIds;

        Optional<byte[]> manifestBytes = reader.descargar(manifestKey(fecha));
        if (manifestBytes.isEmpty()) {
            return ResultadoValidacion.bloqueado("manifest.json no existe", runHash);
        }

        Manifest manifest;
        try {
            manifest = objectMapper.readValue(manifestBytes.get(), Manifest.class);
        } catch (Exception ex) {
            log.warn("Manifest inválido para {}: {}", fecha, ex.getMessage());
            return ResultadoValidacion.bloqueado("manifest.json inválido", runHash);
        }

        if (manifest.fecha() != null && !fecha.equals(fechaDe(manifest.fecha()))) {
            return ResultadoValidacion.bloqueado("manifest.json no corresponde a la fecha", runHash);
        }
        ManifestPaciente paciente = manifest.reportes() == null ? null : manifest.reportes().stream()
                .filter(item -> runHash.equals(item.runHash()))
                .findFirst()
                .orElse(null);
        if (paciente == null) {
            return ResultadoValidacion.bloqueado("paciente no encontrado en manifest.json", runHash);
        }
        if (paciente.error() != null && !paciente.error().isBlank()) {
            return ResultadoValidacion.bloqueado(
                    "manifest.json tiene error: " + paciente.error(), runHash);
        }
        if (!idsBpm.isEmpty() && "ERROR".equalsIgnoreCase(paciente.bpmEstado())) {
            return ResultadoValidacion.bloqueado("manifest.json marca BPM en ERROR", runHash);
        }
        if (!idsGeo.isEmpty() && "ERROR".equalsIgnoreCase(paciente.geolocalizacionEstado())) {
            return ResultadoValidacion.bloqueado("manifest.json marca geolocalización en ERROR", runHash);
        }

        Optional<byte[]> datosBytes = reader.descargar(datosKey(fecha, runHash));
        if (datosBytes.isEmpty()) {
            return ResultadoValidacion.bloqueado("datos.json no existe", runHash);
        }

        Datos datos;
        try {
            datos = objectMapper.readValue(datosBytes.get(), Datos.class);
        } catch (Exception ex) {
            log.warn("datos.json inválido para {} / {}: {}", fecha, runHash, ex.getMessage());
            return ResultadoValidacion.bloqueado("datos.json inválido", runHash);
        }

        if (!fecha.equals(fechaDe(datos.fecha()))) {
            return ResultadoValidacion.bloqueado("datos.json no corresponde a la fecha", runHash);
        }
        if (!runHash.equals(datos.runHash())) {
            return ResultadoValidacion.bloqueado("datos.json no corresponde al paciente", runHash);
        }

        List<BpmItem> bpm = datos.bpm() == null ? List.of() : datos.bpm();
        List<GeoItem> geo = datos.geolocalizacion() == null ? List.of() : datos.geolocalizacion();

        for (BpmItem item : bpm) {
            if (!fecha.equals(fechaDe(item.fecha()))) {
                return ResultadoValidacion.bloqueado("datos.json contiene BPM fuera del día", runHash);
            }
        }
        for (GeoItem item : geo) {
            if (!fecha.equals(fechaDe(item.fecha()))) {
                return ResultadoValidacion.bloqueado("datos.json contiene geolocalización fuera del día", runHash);
            }
        }

        Set<Long> bpmEnSnapshot = bpm.stream()
                .map(BpmItem::idHistorialBpm)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> geoEnSnapshot = geo.stream()
                .map(GeoItem::id)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<Long> bpmFaltantes = idsBpm.stream()
                .filter(id -> !bpmEnSnapshot.contains(id))
                .sorted()
                .toList();
        if (!bpmFaltantes.isEmpty()) {
            return ResultadoValidacion.bloqueado(
                    "faltan IDs BPM en datos.json: " + resumir(bpmFaltantes), runHash);
        }

        List<Long> geoFaltantes = idsGeo.stream()
                .filter(id -> !geoEnSnapshot.contains(id))
                .sorted()
                .toList();
        if (!geoFaltantes.isEmpty()) {
            return ResultadoValidacion.bloqueado(
                    "faltan IDs de geolocalización en datos.json: " + resumir(geoFaltantes), runHash);
        }

        return ResultadoValidacion.ok(runHash, bpmEnSnapshot.size(), geoEnSnapshot.size());
    }

    private String manifestKey(LocalDate fecha) {
        return prefijo + "/diarios/" + fecha + "/manifest.json";
    }

    private String datosKey(LocalDate fecha, String runHash) {
        return prefijo + "/diarios/" + fecha + "/" + runHash + "/datos.json";
    }

    private LocalDate fechaDe(String fecha) {
        if (fecha == null || fecha.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(fecha.substring(0, 10));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private String resumir(List<Long> ids) {
        if (ids.size() <= 10) {
            return ids.toString();
        }
        return new ArrayList<>(ids.subList(0, 10)) + " ... (" + ids.size() + " IDs)";
    }

    private String normalizarPrefijo(String valor) {
        String limpio = valor == null ? "" : valor.trim();
        while (limpio.startsWith("/")) {
            limpio = limpio.substring(1);
        }
        while (limpio.endsWith("/")) {
            limpio = limpio.substring(0, limpio.length() - 1);
        }
        return limpio.isBlank() ? "reportes" : limpio;
    }

    private String sha256(String valor) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("No se pudo calcular el hash SHA-256", ex);
        }
    }

    public record ResultadoValidacion(
            boolean valido,
            String motivo,
            String runHash,
            int bpmEnSnapshot,
            int geoEnSnapshot) {

        static ResultadoValidacion ok(String runHash, int bpmEnSnapshot, int geoEnSnapshot) {
            return new ResultadoValidacion(true, null, runHash, bpmEnSnapshot, geoEnSnapshot);
        }

        static ResultadoValidacion bloqueado(String motivo, String runHash) {
            return new ResultadoValidacion(false, motivo, runHash, 0, 0);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Manifest(String fecha, List<ManifestPaciente> reportes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ManifestPaciente(
            String runHash,
            String bpmEstado,
            String geolocalizacionEstado,
            String error) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Datos(
            int version,
            String fecha,
            String runHash,
            List<BpmItem> bpm,
            List<GeoItem> geolocalizacion) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record BpmItem(Long idHistorialBpm, String fecha) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GeoItem(Long id, String fecha) {
    }
}
