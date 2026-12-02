package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Entity.HistorialBpm;
import com.example.hydra_Crud.app.Entity.HistorialGeolocalizacion;
import com.example.hydra_Crud.app.Repository.HistorialBpmRepository;
import com.example.hydra_Crud.app.Repository.HistorialGeolocalizacionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CleanupService {

    private static final Logger log = LoggerFactory.getLogger(CleanupService.class);
    private static final ObjectMapper mapper = new ObjectMapper();

    @Value("${supabase.s3.endpoint:}") private String endpoint;
    @Value("${supabase.s3.region:us-west-2}") private String region;
    @Value("${supabase.s3.access-key:}") private String accessKey;
    @Value("${supabase.s3.secret-key:}") private String secretKey;
    @Value("${supabase.bucket:Pacientes}") private String bucket;
    // Temporalmente deshabilitado por defecto mientras se completa el backfill a datos.json.
    // Reactivar explícitamente con HYDRA_LIMPIEZA_ENABLED=true cuando el histórico esté verificado.
    @Value("${hydra.limpieza.enabled:false}") private boolean enabled;
    @Value("${hydra.limpieza.dias-retencion:30}") private int diasRetencion;
    @Value("${hydra.limpieza.dry-run:false}") private boolean dryRun;

    @Autowired private HistorialBpmRepository historialBpmRepo;
    @Autowired private HistorialGeolocalizacionRepository historialGeoRepo;
    @Autowired private ReporteSnapshotValidator snapshotValidator;

    private S3Client getS3Client() {
        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .forcePathStyle(true)
                .build();
    }

    @Scheduled(cron = "0 0 23 * * *")
    public void ejecutarLimpiezaDiaria() {
        if (!enabled) {
            log.info("Limpieza de historiales deshabilitada por configuración; se omite.");
            return;
        }
        ejecutarLimpieza(Math.max(1, diasRetencion), dryRun);
    }

    public Map<String, Object> ejecutarManual(Integer diasRetencionParam, Boolean dryRunParam) {
        int dias = diasRetencionParam != null ? Math.max(1, diasRetencionParam) : Math.max(1, diasRetencion);
        boolean dry = dryRunParam != null ? dryRunParam : this.dryRun;
        return ejecutarLimpieza(dias, dry);
    }

    public Map<String, Object> ejecutarLimpieza(int dias, boolean dry) {
        log.info("=== Iniciando limpieza de historiales dias={} dryRun={} ===", dias, dry);
        LocalDateTime fechaCorte = LocalDateTime.now().minusDays(dias);
        String fechaArchivo = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("diasRetencion", dias);
        res.put("dryRun", dry);
        res.put("fechaCorte", fechaCorte.toString());
        res.put("fechaArchivo", fechaArchivo);
        res.put("validacionDatosJson", true);

        try {
            res.put("bpm", archivarBpm(fechaCorte, fechaArchivo, dry));
        } catch (Exception e) {
            log.error("Error archivando BPM: {}", e.getMessage(), e);
            res.put("bpmError", e.getMessage());
        }

        try {
            res.put("geo", archivarGeolocalizacion(fechaCorte, fechaArchivo, dry));
        } catch (Exception e) {
            log.error("Error archivando geolocalizacion: {}", e.getMessage(), e);
            res.put("geoError", e.getMessage());
        }

        log.info("=== Limpieza de historiales completada ===");
        return res;
    }

    private Map<String, Object> archivarBpm(LocalDateTime fechaCorte, String fechaArchivo, boolean dry) {
        List<HistorialBpm> registros = historialBpmRepo.findByFechaBefore(fechaCorte);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("encontrados", registros.size());
        if (registros.isEmpty()) {
            log.info("No hay registros BPM anteriores a {}", fechaCorte);
            r.put("validados", 0);
            r.put("bloqueados", 0);
            r.put("archivados", 0);
            r.put("eliminados", 0);
            r.put("detalleBloqueados", List.of());
            return r;
        }

        List<Map<String, Object>> bloqueados = new ArrayList<>();
        List<HistorialBpm> validados = new ArrayList<>();
        int registrosBloqueados = 0;

        for (HistorialBpm h : registros) {
            if (h.getRunP() == null || h.getRunP().isBlank() || h.getFecha() == null) {
                bloqueados.add(bloqueo(null,
                        h.getFecha() != null ? h.getFecha().toLocalDate() : null,
                        "runP o fecha nula", 1));
                registrosBloqueados++;
            }
        }

        Map<GrupoKey, List<HistorialBpm>> grupos = agruparBpmPorPacienteYFecha(registros);
        int gruposValidados = 0;

        for (Map.Entry<GrupoKey, List<HistorialBpm>> entry : grupos.entrySet()) {
            GrupoKey key = entry.getKey();
            List<HistorialBpm> datos = entry.getValue();
            Set<Long> ids = datos.stream()
                    .map(HistorialBpm::getIdHistorialBpm)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            if (ids.size() != datos.size()) {
                bloqueados.add(bloqueo(null, key.fecha(), "registros BPM sin ID", datos.size()));
                registrosBloqueados += datos.size();
                continue;
            }

            ReporteSnapshotValidator.ResultadoValidacion validacion =
                    snapshotValidator.validar(key.fecha(), key.runP(), ids, Set.of());
            if (validacion.valido()) {
                validados.addAll(datos);
                gruposValidados++;
            } else {
                bloqueados.add(bloqueo(validacion.runHash(), key.fecha(), validacion.motivo(), datos.size()));
                registrosBloqueados += datos.size();
                log.warn("BPM bloqueado para fecha={} runHash={}: {}",
                        key.fecha(), validacion.runHash(), validacion.motivo());
            }
        }

        r.put("validados", validados.size());
        r.put("gruposValidados", gruposValidados);
        r.put("bloqueados", registrosBloqueados);
        r.put("gruposBloqueados", bloqueados.size());
        r.put("detalleBloqueados", bloqueados);

        if (validados.isEmpty()) {
            log.warn("No hay registros BPM validados contra datos.json; no se archiva ni elimina nada");
            r.put("archivados", 0);
            r.put("eliminados", 0);
            return r;
        }

        log.info("BPM validados contra datos.json: {} registros; bloqueados: {} registros",
                validados.size(), registrosBloqueados);
        Map<String, List<HistorialBpm>> porPaciente = agruparBpmPorPaciente(validados);

        List<Long> idsArchivados = new ArrayList<>();
        try (S3Client s3 = getS3Client()) {
            for (Map.Entry<String, List<HistorialBpm>> entry : porPaciente.entrySet()) {
                String runP = entry.getKey();
                List<HistorialBpm> datos = entry.getValue();
                String path = "historiales/bpm/" + runP + "/bpm_" + fechaArchivo + ".json";

                ObjectNode root = mapper.createObjectNode();
                root.put("runPacienteCifrado", runP);
                root.put("tipo", "historial_bpm");
                root.put("fechaExportacion", fechaArchivo);
                root.put("fechaCorte", fechaCorte.toString());
                root.put("registrosOriginales", datos.size());
                root.put("datosJsonValidado", true);

                ArrayNode arr = root.putArray("registros");
                for (HistorialBpm h : datos) {
                    ObjectNode nodo = arr.addObject();
                    nodo.put("id", h.getIdHistorialBpm());
                    nodo.put("run_p", h.getRunP());
                    nodo.put("valor_bpm", h.getValorBpm());
                    nodo.put("spo2", h.getSpo2());
                    nodo.put("fecha", h.getFecha() != null ? h.getFecha().toString() : null);
                }

                byte[] payload = mapper.writeValueAsBytes(root);
                if (dry) {
                    log.info("DRY-RUN BPM: se archivarían {} ({} registros validados)", path, datos.size());
                    datos.forEach(h -> { if (h.getIdHistorialBpm() != null) idsArchivados.add(h.getIdHistorialBpm()); });
                    continue;
                }

                s3.putObject(
                        PutObjectRequest.builder().bucket(bucket).key(path)
                                .contentType("application/json").build(),
                        RequestBody.fromBytes(payload));
                verificarObjeto(s3, path);

                for (HistorialBpm h : datos) {
                    if (h.getIdHistorialBpm() != null) idsArchivados.add(h.getIdHistorialBpm());
                }
                log.info("BPM archivado y verificado: {} ({} registros)", path, datos.size());
            }
        } catch (Exception e) {
            log.error("Error archivando BPM en S3, se conservan los registros: {}", e.getMessage(), e);
            throw new RuntimeException("Error archivando BPM en S3: " + e.getMessage(), e);
        }

        r.put("archivados", idsArchivados.size());
        r.put("gruposPacientes", porPaciente.size());
        if (dry) {
            log.info("DRY-RUN BPM: no se eliminan registros");
            r.put("eliminados", 0);
            return r;
        }
        if (idsArchivados.isEmpty()) {
            log.warn("No se eliminaron registros BPM: no hubo IDs archivados verificados");
            r.put("eliminados", 0);
            return r;
        }
        historialBpmRepo.deleteAllByIdInBatch(idsArchivados);
        log.info("Registros BPM antiguos eliminados de la base de datos: {}", idsArchivados.size());
        r.put("eliminados", idsArchivados.size());
        return r;
    }

    private Map<String, Object> archivarGeolocalizacion(LocalDateTime fechaCorte, String fechaArchivo, boolean dry) {
        List<HistorialGeolocalizacion> registros = historialGeoRepo.findByFechaBefore(fechaCorte);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("encontrados", registros.size());
        if (registros.isEmpty()) {
            log.info("No hay registros geolocalizacion anteriores a {}", fechaCorte);
            r.put("validados", 0);
            r.put("bloqueados", 0);
            r.put("archivados", 0);
            r.put("eliminados", 0);
            r.put("detalleBloqueados", List.of());
            return r;
        }

        List<Map<String, Object>> bloqueados = new ArrayList<>();
        List<HistorialGeolocalizacion> validados = new ArrayList<>();
        int registrosBloqueados = 0;

        for (HistorialGeolocalizacion h : registros) {
            if (h.getRunP() == null || h.getRunP().isBlank() || h.getFecha() == null) {
                bloqueados.add(bloqueo(null,
                        h.getFecha() != null ? h.getFecha().toLocalDate() : null,
                        "runP o fecha nula", 1));
                registrosBloqueados++;
            }
        }

        Map<GrupoKey, List<HistorialGeolocalizacion>> grupos = agruparGeoPorPacienteYFecha(registros);
        int gruposValidados = 0;

        for (Map.Entry<GrupoKey, List<HistorialGeolocalizacion>> entry : grupos.entrySet()) {
            GrupoKey key = entry.getKey();
            List<HistorialGeolocalizacion> datos = entry.getValue();
            Set<Long> ids = datos.stream()
                    .map(HistorialGeolocalizacion::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            if (ids.size() != datos.size()) {
                bloqueados.add(bloqueo(null, key.fecha(), "registros de geolocalización sin ID", datos.size()));
                registrosBloqueados += datos.size();
                continue;
            }

            ReporteSnapshotValidator.ResultadoValidacion validacion =
                    snapshotValidator.validar(key.fecha(), key.runP(), Set.of(), ids);
            if (validacion.valido()) {
                validados.addAll(datos);
                gruposValidados++;
            } else {
                bloqueados.add(bloqueo(validacion.runHash(), key.fecha(), validacion.motivo(), datos.size()));
                registrosBloqueados += datos.size();
                log.warn("Geolocalización bloqueada para fecha={} runHash={}: {}",
                        key.fecha(), validacion.runHash(), validacion.motivo());
            }
        }

        r.put("validados", validados.size());
        r.put("gruposValidados", gruposValidados);
        r.put("bloqueados", registrosBloqueados);
        r.put("gruposBloqueados", bloqueados.size());
        r.put("detalleBloqueados", bloqueados);

        if (validados.isEmpty()) {
            log.warn("No hay registros de geolocalización validados contra datos.json; no se archiva ni elimina nada");
            r.put("archivados", 0);
            r.put("eliminados", 0);
            return r;
        }

        log.info("Geolocalización validada contra datos.json: {} registros; bloqueados: {} registros",
                validados.size(), registrosBloqueados);
        Map<String, List<HistorialGeolocalizacion>> porPaciente = agruparGeoPorPaciente(validados);

        List<Long> idsArchivados = new ArrayList<>();
        try (S3Client s3 = getS3Client()) {
            for (Map.Entry<String, List<HistorialGeolocalizacion>> entry : porPaciente.entrySet()) {
                String runP = entry.getKey();
                List<HistorialGeolocalizacion> datos = entry.getValue();
                String path = "historiales/geo/" + runP + "/geo_" + fechaArchivo + ".json";

                ObjectNode root = mapper.createObjectNode();
                root.put("runPacienteCifrado", runP);
                root.put("tipo", "historial_geolocalizacion");
                root.put("fechaExportacion", fechaArchivo);
                root.put("fechaCorte", fechaCorte.toString());
                root.put("registrosOriginales", datos.size());
                root.put("datosJsonValidado", true);

                ArrayNode arr = root.putArray("registros");
                for (HistorialGeolocalizacion h : datos) {
                    ObjectNode nodo = arr.addObject();
                    nodo.put("id", h.getId());
                    nodo.put("run_p", h.getRunP());
                    nodo.put("fecha", h.getFecha() != null ? h.getFecha().toString() : null);
                    nodo.put("hora", h.getHora() != null ? h.getHora().toString() : null);
                    nodo.put("latitud", h.getLatitud());
                    nodo.put("longitud", h.getLongitud());
                }

                byte[] payload = mapper.writeValueAsBytes(root);
                if (dry) {
                    log.info("DRY-RUN GEO: se archivarían {} ({} registros validados)", path, datos.size());
                    datos.forEach(h -> { if (h.getId() != null) idsArchivados.add(h.getId()); });
                    continue;
                }

                s3.putObject(
                        PutObjectRequest.builder().bucket(bucket).key(path)
                                .contentType("application/json").build(),
                        RequestBody.fromBytes(payload));
                verificarObjeto(s3, path);

                for (HistorialGeolocalizacion h : datos) {
                    if (h.getId() != null) idsArchivados.add(h.getId());
                }
                log.info("Geo archivado y verificado: {} ({} registros)", path, datos.size());
            }
        } catch (Exception e) {
            log.error("Error archivando geolocalizacion en S3, se conservan los registros: {}", e.getMessage(), e);
            throw new RuntimeException("Error archivando geolocalizacion en S3: " + e.getMessage(), e);
        }

        r.put("archivados", idsArchivados.size());
        r.put("gruposPacientes", porPaciente.size());
        if (dry) {
            log.info("DRY-RUN GEO: no se eliminan registros");
            r.put("eliminados", 0);
            return r;
        }
        if (idsArchivados.isEmpty()) {
            log.warn("No se eliminaron registros geolocalizacion: no hubo IDs archivados verificados");
            r.put("eliminados", 0);
            return r;
        }
        historialGeoRepo.deleteAllByIdInBatch(idsArchivados);
        log.info("Registros geolocalizacion antiguos eliminados de la base de datos: {}", idsArchivados.size());
        r.put("eliminados", idsArchivados.size());
        return r;
    }

    private Map<GrupoKey, List<HistorialBpm>> agruparBpmPorPacienteYFecha(List<HistorialBpm> registros) {
        Map<GrupoKey, List<HistorialBpm>> grupos = new LinkedHashMap<>();
        for (HistorialBpm registro : registros) {
            if (registro.getRunP() == null || registro.getRunP().isBlank() || registro.getFecha() == null) {
                continue;
            }
            GrupoKey key = new GrupoKey(registro.getRunP().trim(), registro.getFecha().toLocalDate());
            grupos.computeIfAbsent(key, k -> new ArrayList<>()).add(registro);
        }
        return grupos;
    }

    private Map<GrupoKey, List<HistorialGeolocalizacion>> agruparGeoPorPacienteYFecha(
            List<HistorialGeolocalizacion> registros) {
        Map<GrupoKey, List<HistorialGeolocalizacion>> grupos = new LinkedHashMap<>();
        for (HistorialGeolocalizacion registro : registros) {
            if (registro.getRunP() == null || registro.getRunP().isBlank() || registro.getFecha() == null) {
                continue;
            }
            GrupoKey key = new GrupoKey(registro.getRunP().trim(), registro.getFecha().toLocalDate());
            grupos.computeIfAbsent(key, k -> new ArrayList<>()).add(registro);
        }
        return grupos;
    }

    private Map<String, List<HistorialBpm>> agruparBpmPorPaciente(List<HistorialBpm> registros) {
        Map<String, List<HistorialBpm>> porPaciente = new LinkedHashMap<>();
        for (HistorialBpm registro : registros) {
            String runP = registro.getRunP().trim();
            porPaciente.computeIfAbsent(runP, k -> new ArrayList<>()).add(registro);
        }
        return porPaciente;
    }

    private Map<String, List<HistorialGeolocalizacion>> agruparGeoPorPaciente(List<HistorialGeolocalizacion> registros) {
        Map<String, List<HistorialGeolocalizacion>> porPaciente = new LinkedHashMap<>();
        for (HistorialGeolocalizacion registro : registros) {
            String runP = registro.getRunP().trim();
            porPaciente.computeIfAbsent(runP, k -> new ArrayList<>()).add(registro);
        }
        return porPaciente;
    }

    private Map<String, Object> bloqueo(String runHash, LocalDate fecha, String motivo, int registros) {
        Map<String, Object> bloqueo = new LinkedHashMap<>();
        bloqueo.put("fecha", fecha != null ? fecha.toString() : null);
        bloqueo.put("runHash", runHash);
        bloqueo.put("motivo", motivo);
        bloqueo.put("registros", registros);
        return bloqueo;
    }

    private void verificarObjeto(S3Client s3, String path) {
        try {
            s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(path).build());
        } catch (NoSuchKeyException e) {
            throw new IllegalStateException("El objeto archivado no existe en S3: " + path, e);
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                throw new IllegalStateException("El objeto archivado no existe en S3: " + path, e);
            }
            throw e;
        }
    }

    private record GrupoKey(String runP, LocalDate fecha) {
    }
}
