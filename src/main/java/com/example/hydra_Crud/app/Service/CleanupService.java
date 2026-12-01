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

import java.net.URI;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

        log.info("=== Iniciando limpieza diaria de historiales ===");
        LocalDateTime fechaCorte = LocalDateTime.now().minusDays(Math.max(1, diasRetencion));
        String fechaArchivo = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE);

        try {
            archivarBpm(fechaCorte, fechaArchivo);
        } catch (Exception e) {
            log.error("Error archivando BPM: {}", e.getMessage(), e);
        }

        try {
            archivarGeolocalizacion(fechaCorte, fechaArchivo);
        } catch (Exception e) {
            log.error("Error archivando geolocalizacion: {}", e.getMessage(), e);
        }

        log.info("=== Limpieza diaria completada ===");
    }

    private void archivarBpm(LocalDateTime fechaCorte, String fechaArchivo) {
        List<HistorialBpm> registros = historialBpmRepo.findByFechaBefore(fechaCorte);
        if (registros.isEmpty()) {
            log.info("No hay registros BPM anteriores a {}", fechaCorte);
            return;
        }

        log.info("Encontrados {} registros BPM para archivar (dryRun={})", registros.size(), dryRun);
        Map<String, List<HistorialBpm>> porPaciente = agruparBpmPorPaciente(registros);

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
                if (dryRun) {
                    log.info("DRY-RUN BPM: se archivaría {} ({} registros)", path, datos.size());
                    continue;
                }

                s3.putObject(
                        PutObjectRequest.builder().bucket(bucket).key(path)
                                .contentType("application/json").build(),
                        RequestBody.fromBytes(payload));
                verificarObjeto(s3, path);

                for (HistorialBpm h : datos) {
                    if (h.getIdHistorialBpm() != null) {
                        idsArchivados.add(h.getIdHistorialBpm());
                    }
                }
                log.info("BPM archivado y verificado: {} ({} registros)", path, datos.size());
            }
        } catch (Exception e) {
            log.error("Error archivando BPM en S3, se conservan los registros: {}", e.getMessage(), e);
            return;
        }

        if (dryRun) {
            log.info("DRY-RUN BPM: no se eliminan registros");
            return;
        }

        if (idsArchivados.isEmpty()) {
            log.warn("No se eliminaron registros BPM: no hubo IDs archivados verificados");
            return;
        }

        historialBpmRepo.deleteAllByIdInBatch(idsArchivados);
        log.info("Registros BPM antiguos eliminados de la base de datos: {}", idsArchivados.size());
    }

    private void archivarGeolocalizacion(LocalDateTime fechaCorte, String fechaArchivo) {
        List<HistorialGeolocalizacion> registros = historialGeoRepo.findByFechaBefore(fechaCorte);
        if (registros.isEmpty()) {
            log.info("No hay registros geolocalizacion anteriores a {}", fechaCorte);
            return;
        }

        log.info("Encontrados {} registros geolocalizacion para archivar (dryRun={})", registros.size(), dryRun);
        Map<String, List<HistorialGeolocalizacion>> porPaciente = agruparGeoPorPaciente(registros);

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
                if (dryRun) {
                    log.info("DRY-RUN GEO: se archivaría {} ({} registros)", path, datos.size());
                    continue;
                }

                s3.putObject(
                        PutObjectRequest.builder().bucket(bucket).key(path)
                                .contentType("application/json").build(),
                        RequestBody.fromBytes(payload));
                verificarObjeto(s3, path);

                for (HistorialGeolocalizacion h : datos) {
                    if (h.getId() != null) {
                        idsArchivados.add(h.getId());
                    }
                }
                log.info("Geo archivado y verificado: {} ({} registros)", path, datos.size());
            }
        } catch (Exception e) {
            log.error("Error archivando geolocalizacion en S3, se conservan los registros: {}", e.getMessage(), e);
            return;
        }

        if (dryRun) {
            log.info("DRY-RUN GEO: no se eliminan registros");
            return;
        }

        if (idsArchivados.isEmpty()) {
            log.warn("No se eliminaron registros geolocalizacion: no hubo IDs archivados verificados");
            return;
        }

        historialGeoRepo.deleteAllByIdInBatch(idsArchivados);
        log.info("Registros geolocalizacion antiguos eliminados de la base de datos: {}", idsArchivados.size());
    }

    private Map<String, List<HistorialBpm>> agruparBpmPorPaciente(List<HistorialBpm> registros) {
        Map<String, List<HistorialBpm>> porPaciente = new LinkedHashMap<>();
        for (HistorialBpm registro : registros) {
            String runP = registro.getRunP();
            if (runP == null || runP.isBlank()) {
                runP = "sin-run";
            }
            porPaciente.computeIfAbsent(runP, k -> new ArrayList<>()).add(registro);
        }
        return porPaciente;
    }

    private Map<String, List<HistorialGeolocalizacion>> agruparGeoPorPaciente(List<HistorialGeolocalizacion> registros) {
        Map<String, List<HistorialGeolocalizacion>> porPaciente = new LinkedHashMap<>();
        for (HistorialGeolocalizacion registro : registros) {
            String runP = registro.getRunP();
            if (runP == null || runP.isBlank()) {
                runP = "sin-run";
            }
            porPaciente.computeIfAbsent(runP, k -> new ArrayList<>()).add(registro);
        }
        return porPaciente;
    }

    private void verificarObjeto(S3Client s3, String path) {
        try {
            s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(path).build());
        } catch (NoSuchKeyException e) {
            throw new IllegalStateException("El objeto archivado no existe en S3: " + path, e);
        }
    }
}
