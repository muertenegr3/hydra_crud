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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Purga manual de las tablas de origen. Primero crea y verifica un respaldo
 * completo en S3; solo despues borra por lotes. No usa TRUNCATE y no toca los
 * snapshots de Storage que alimentan el dashboard.
 */
@Service
public class PurgaService {

    private static final Logger log = LoggerFactory.getLogger(PurgaService.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final int TAMANO_LOTE = 500;

    private final HistorialBpmRepository historialBpmRepo;
    private final HistorialGeolocalizacionRepository historialGeoRepo;
    private final PurgaBackupService backupService;

    public PurgaService(HistorialBpmRepository historialBpmRepo,
                        HistorialGeolocalizacionRepository historialGeoRepo,
                        PurgaBackupService backupService) {
        this.historialBpmRepo = historialBpmRepo;
        this.historialGeoRepo = historialGeoRepo;
        this.backupService = backupService;
    }

    @Transactional
    public Map<String, Object> ejecutar(boolean dryRun, boolean confirmar) {
        if (!dryRun && !confirmar) {
            throw new IllegalArgumentException(
                    "La purga real requiere confirmar=true ademas de dryRun=false");
        }

        LocalDateTime ahora = LocalDateTime.now();
        String fechaPurga = ahora.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        String idPurga = ahora.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        String prefijo = "historiales/purga/" + idPurga + "/";

        List<HistorialBpm> bpm = historialBpmRepo.findAll();
        List<HistorialGeolocalizacion> geo = historialGeoRepo.findAll();
        validarIds(bpm, geo);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("dryRun", dryRun);
        res.put("confirmado", confirmar);
        res.put("alcance", "historial_bpm + historial_geolocalizacion");
        res.put("storageIntacto", true);
        res.put("fechaPurga", fechaPurga);
        res.put("prefijoBackup", prefijo);

        Map<String, Object> bpmRes = new LinkedHashMap<>();
        bpmRes.put("encontrados", bpm.size());
        bpmRes.put("aEliminar", bpm.size());
        res.put("bpm", bpmRes);

        Map<String, Object> geoRes = new LinkedHashMap<>();
        geoRes.put("encontrados", geo.size());
        geoRes.put("aEliminar", geo.size());
        res.put("geo", geoRes);

        if (dryRun) {
            log.info("DRY-RUN PURGA: bpm={} geo={}; no se escribe ni se elimina nada",
                    bpm.size(), geo.size());
            res.put("backup", "no se escribe en dry-run");
            res.put("eliminados", 0);
            return res;
        }

        log.info("=== Iniciando purga real: bpm={} geo={} ===", bpm.size(), geo.size());

        byte[] bpmPayload = crearBackupBpm(bpm, fechaPurga);
        byte[] geoPayload = crearBackupGeo(geo, fechaPurga);

        PurgaBackupService.Backup bpmBackup =
                backupService.archivar(prefijo + "historial_bpm.json", bpmPayload);
        PurgaBackupService.Backup geoBackup =
                backupService.archivar(prefijo + "historial_geolocalizacion.json", geoPayload);

        byte[] manifiestoPayload = crearManifiesto(
                prefijo, fechaPurga, bpm, geo, bpmBackup, geoBackup);
        PurgaBackupService.Backup manifiestoBackup =
                backupService.archivar(prefijo + "manifest.json", manifiestoPayload);

        bpmRes.put("backup", backupInfo(bpmBackup));
        geoRes.put("backup", backupInfo(geoBackup));
        res.put("manifest", backupInfo(manifiestoBackup));

        // El borrado comienza solo despues de que los tres objetos fueron verificados.
        int bpmEliminados = eliminarBpm(bpm);
        int geoEliminados = eliminarGeo(geo);

        bpmRes.put("eliminados", bpmEliminados);
        geoRes.put("eliminados", geoEliminados);
        res.put("eliminados", bpmEliminados + geoEliminados);
        res.put("bpmRestantes", historialBpmRepo.count());
        res.put("geoRestantes", historialGeoRepo.count());

        log.info("=== Purga completada: bpmEliminados={} geoEliminados={} ===",
                bpmEliminados, geoEliminados);
        return res;
    }

    private void validarIds(List<HistorialBpm> bpm, List<HistorialGeolocalizacion> geo) {
        if (bpm.stream().anyMatch(h -> h.getIdHistorialBpm() == null)) {
            throw new IllegalStateException("Hay registros BPM sin ID; no se purga nada");
        }
        if (geo.stream().anyMatch(h -> h.getId() == null)) {
            throw new IllegalStateException("Hay registros geo sin ID; no se purga nada");
        }
    }

    private byte[] crearBackupBpm(List<HistorialBpm> registros, String fechaPurga) {
        ObjectNode root = mapper.createObjectNode();
        root.put("tipo", "respaldo_purga_historial_bpm");
        root.put("tabla", "historial_bpm");
        root.put("fechaPurga", fechaPurga);
        root.put("registrosOriginales", registros.size());

        ArrayNode arr = root.putArray("registros");
        for (HistorialBpm h : registros) {
            ObjectNode nodo = arr.addObject();
            nodo.put("id", h.getIdHistorialBpm());
            nodo.put("run_p", h.getRunP());
            nodo.put("valor_bpm", h.getValorBpm());
            nodo.put("spo2", h.getSpo2());
            nodo.put("fecha", h.getFecha() != null ? h.getFecha().toString() : null);
        }
        return serializar(root);
    }

    private byte[] crearBackupGeo(List<HistorialGeolocalizacion> registros, String fechaPurga) {
        ObjectNode root = mapper.createObjectNode();
        root.put("tipo", "respaldo_purga_historial_geolocalizacion");
        root.put("tabla", "historial_geolocalizacion");
        root.put("fechaPurga", fechaPurga);
        root.put("registrosOriginales", registros.size());

        ArrayNode arr = root.putArray("registros");
        for (HistorialGeolocalizacion h : registros) {
            ObjectNode nodo = arr.addObject();
            nodo.put("id", h.getId());
            nodo.put("run_p", h.getRunP());
            nodo.put("fecha", h.getFecha() != null ? h.getFecha().toString() : null);
            nodo.put("hora", h.getHora() != null ? h.getHora().toString() : null);
            nodo.put("latitud", h.getLatitud());
            nodo.put("longitud", h.getLongitud());
        }
        return serializar(root);
    }

    private byte[] crearManifiesto(String prefijo, String fechaPurga,
                                   List<HistorialBpm> bpm,
                                   List<HistorialGeolocalizacion> geo,
                                   PurgaBackupService.Backup bpmBackup,
                                   PurgaBackupService.Backup geoBackup) {
        ObjectNode root = mapper.createObjectNode();
        root.put("tipo", "manifiesto_purga_historiales");
        root.put("fechaPurga", fechaPurga);
        root.put("prefijoBackup", prefijo);
        root.put("storageIntacto", true);

        ObjectNode bpmNodo = root.putObject("bpm");
        bpmNodo.put("tabla", "historial_bpm");
        bpmNodo.put("registros", bpm.size());
        bpmNodo.put("key", bpmBackup.key());
        bpmNodo.put("sha256", bpmBackup.sha256());
        bpmNodo.put("bytes", bpmBackup.bytes());

        ObjectNode geoNodo = root.putObject("geo");
        geoNodo.put("tabla", "historial_geolocalizacion");
        geoNodo.put("registros", geo.size());
        geoNodo.put("key", geoBackup.key());
        geoNodo.put("sha256", geoBackup.sha256());
        geoNodo.put("bytes", geoBackup.bytes());

        return serializar(root);
    }

    private byte[] serializar(ObjectNode root) {
        try {
            return mapper.writeValueAsBytes(root);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo serializar el respaldo de la purga", e);
        }
    }

    private Map<String, Object> backupInfo(PurgaBackupService.Backup backup) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("key", backup.key());
        info.put("sha256", backup.sha256());
        info.put("bytes", backup.bytes());
        return info;
    }

    private int eliminarBpm(List<HistorialBpm> registros) {
        List<Long> ids = new ArrayList<>(registros.stream()
                .map(HistorialBpm::getIdHistorialBpm)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        eliminarEnLotes(ids, historialBpmRepo::deleteAllByIdInBatch);
        return ids.size();
    }

    private int eliminarGeo(List<HistorialGeolocalizacion> registros) {
        List<Long> ids = new ArrayList<>(registros.stream()
                .map(HistorialGeolocalizacion::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        eliminarEnLotes(ids, historialGeoRepo::deleteAllByIdInBatch);
        return ids.size();
    }

    private void eliminarEnLotes(List<Long> ids, BorradoPorLote borrado) {
        for (int desde = 0; desde < ids.size(); desde += TAMANO_LOTE) {
            int hasta = Math.min(desde + TAMANO_LOTE, ids.size());
            borrado.eliminar(ids.subList(desde, hasta));
        }
    }

    @FunctionalInterface
    private interface BorradoPorLote {
        void eliminar(List<Long> ids);
    }
}
