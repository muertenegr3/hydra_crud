package com.example.hydra_Crud.app.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;

@Service
public class ProtesisGestionService {

    private static final Logger log = LoggerFactory.getLogger(ProtesisGestionService.class);

    private static final List<String> MODELOS = List.of(
            "Hydra Bi\u00f3nica RX-7",
            "Brazos de Gorila",
            "Garras de Mantis",
            "Monocable T\u00e9cnico"
    );

    private final JdbcTemplate jdbc;

    public ProtesisGestionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record CrearSolicitudRequest(
            String pacienteRunP,
            String empleadoRun,
            Integer stockProtesisIdItem,
            String justificacion
    ) {}

    @PostConstruct
    public void inicializarEsquema() {
        try {
            jdbc.execute("ALTER TABLE empleados_rol ALTER COLUMN empleados_run TYPE VARCHAR(1000)");
            jdbc.execute("ALTER TABLE solicitud ALTER COLUMN paciente_run_p TYPE VARCHAR(1000)");
            jdbc.execute("ALTER TABLE solicitud ALTER COLUMN empleados_run TYPE VARCHAR(1000)");
            jdbc.execute("ALTER TABLE solicitud ALTER COLUMN empleados_run2 TYPE VARCHAR(1000)");
            jdbc.execute("ALTER TABLE solicitud ALTER COLUMN empleados_rol_empleados_run TYPE VARCHAR(1000)");
            jdbc.execute("ALTER TABLE solicitud ALTER COLUMN descripcion TYPE TEXT");
            jdbc.execute("ALTER TABLE protesis ALTER COLUMN paciente_run_p TYPE VARCHAR(1000)");
            jdbc.execute("ALTER TABLE solicitud ADD COLUMN IF NOT EXISTS stock_protesis_id_item INTEGER");

            asegurarIdentidad("solicitud", "id_solicitud");
            asegurarIdentidad("tipo_protesis", "id_tipo");
            asegurarIdentidad("stock_protesis", "id_item");

            Integer fk = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM pg_constraint WHERE conname = ?",
                    Integer.class,
                    "solicitud_stock_protesis_fk"
            );
            if (fk != null && fk == 0) {
                jdbc.execute("ALTER TABLE solicitud ADD CONSTRAINT solicitud_stock_protesis_fk "
                        + "FOREIGN KEY (stock_protesis_id_item) REFERENCES stock_protesis(id_item)");
            }

            for (String nombre : MODELOS) {
                Integer tipos = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM tipo_protesis WHERE lower(nombre) = lower(?)",
                        Integer.class,
                        nombre
                );
                if (tipos != null && tipos == 0) {
                    jdbc.update("INSERT INTO tipo_protesis (nombre) VALUES (?)", nombre);
                }
            }

            Integer clinicaId = jdbc.query(
                    "SELECT id_clinica FROM clinica ORDER BY id_clinica LIMIT 1",
                    rs -> rs.next() ? rs.getInt(1) : null
            );

            if (clinicaId != null) {
                for (String nombre : MODELOS) {
                    Integer tipoId = jdbc.queryForObject(
                            "SELECT id_tipo FROM tipo_protesis WHERE lower(nombre) = lower(?) ORDER BY id_tipo LIMIT 1",
                            Integer.class,
                            nombre
                    );
                    Integer stock = jdbc.queryForObject(
                            "SELECT COUNT(*) FROM stock_protesis WHERE lower(nombre) = lower(?)",
                            Integer.class,
                            nombre
                    );
                    if (stock != null && stock == 0 && tipoId != null) {
                        jdbc.update(
                                "INSERT INTO stock_protesis "
                                        + "(nombre, stock, stock_minimo, tipo_protesis_id_tipo, clinica_id_clinica) "
                                        + "VALUES (?, 5, 1, ?, ?)",
                                nombre,
                                tipoId,
                                clinicaId
                        );
                    }
                }
            }

            jdbc.update("INSERT INTO empleados_rol (rol_id_rol, empleados_run) "
                    + "SELECT e.rol_id_rol, e.run FROM empleados e "
                    + "WHERE e.rol_id_rol IS NOT NULL ON CONFLICT DO NOTHING");

            log.info("Esquema y catálogo de prótesis listos");
        } catch (Exception e) {
            log.error("No se pudo preparar el esquema de prótesis: {}", e.getMessage());
        }
    }

    private void asegurarIdentidad(String tabla, String columna) {
        Map<String, Object> col = jdbc.queryForMap(
                "SELECT is_identity, column_default FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?",
                tabla,
                columna
        );
        boolean identidad = "YES".equalsIgnoreCase(String.valueOf(col.get("is_identity")));
        String defecto = col.get("column_default") == null ? "" : String.valueOf(col.get("column_default"));
        if (!identidad && !defecto.contains("nextval")) {
            jdbc.execute("ALTER TABLE " + tabla + " ALTER COLUMN " + columna
                    + " ADD GENERATED BY DEFAULT AS IDENTITY");
        }
    }

    public List<Map<String, Object>> listarCatalogo() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT s.id_item, s.nombre, s.stock, s.stock_minimo,
                       s.tipo_protesis_id_tipo, t.nombre AS tipo_nombre,
                       s.clinica_id_clinica, c.nombre AS clinica_nombre
                FROM stock_protesis s
                LEFT JOIN tipo_protesis t ON t.id_tipo = s.tipo_protesis_id_tipo
                LEFT JOIN clinica c ON c.id_clinica = s.clinica_id_clinica
                ORDER BY s.id_item
                """);

        List<Map<String, Object>> resultado = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("idItem", row.get("id_item"));
            dto.put("nombre", row.get("nombre"));
            dto.put("stock", row.get("stock"));
            dto.put("stockMinimo", row.get("stock_minimo"));
            dto.put("tipoId", row.get("tipo_protesis_id_tipo"));
            dto.put("tipoNombre", row.get("tipo_nombre"));
            dto.put("clinicaId", row.get("clinica_id_clinica"));
            dto.put("clinicaNombre", row.get("clinica_nombre"));
            dto.put("costo", costo(String.valueOf(row.get("nombre"))));
            resultado.add(dto);
        }
        return resultado;
    }

    public List<Map<String, Object>> listarPendientes() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT s.id_solicitud, s.paciente_run_p, s.descripcion, s.stock_protesis_id_item,
                       COALESCE(st.nombre, 'Sin modelo') AS modelo,
                       p.nombre AS paciente_nombre, p.apellido_paterno, p.apellido_materno
                FROM solicitud s
                JOIN paciente p ON p.run_p = s.paciente_run_p
                LEFT JOIN stock_protesis st ON st.id_item = s.stock_protesis_id_item
                LEFT JOIN protesis pr ON pr.solicitud_id_solicitud = s.id_solicitud
                WHERE pr.solicitud_id_solicitud IS NULL
                ORDER BY s.id_solicitud DESC
                """);

        List<Map<String, Object>> resultado = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            resultado.add(toSolicitud(row));
        }
        return resultado;
    }

    public List<Map<String, Object>> listarPorPaciente(String pacienteRunP) {
        String run = norm(pacienteRunP);
        if (run.isEmpty()) {
            throw new IllegalArgumentException("Falta el RUN del paciente");
        }

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT pr.solicitud_id_solicitud, pr.id_protesis, pr.paciente_run_p,
                       COALESCE(st.nombre, 'Sin modelo') AS modelo,
                       p.nombre AS paciente_nombre, p.apellido_paterno, p.apellido_materno
                FROM protesis pr
                JOIN paciente p ON p.run_p = pr.paciente_run_p
                LEFT JOIN stock_protesis st ON st.id_item = pr.stock_protesis_id_item
                WHERE pr.paciente_run_p = ?
                ORDER BY pr.solicitud_id_solicitud DESC
                """, run);

        List<Map<String, Object>> resultado = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            resultado.add(toProtesis(row));
        }
        return resultado;
    }

    @Transactional
    public Map<String, Object> crearSolicitud(CrearSolicitudRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Solicitud vacía");
        }

        String pacienteRun = norm(req.pacienteRunP());
        String empleadoRun = norm(req.empleadoRun());
        String justificacion = req.justificacion() == null ? "" : req.justificacion().trim();

        if (pacienteRun.isEmpty()) {
            throw new IllegalArgumentException("Falta el RUN del paciente");
        }
        if (empleadoRun.isEmpty()) {
            throw new IllegalArgumentException("Falta el RUN del médico");
        }
        if (req.stockProtesisIdItem() == null) {
            throw new IllegalArgumentException("Falta el modelo de prótesis");
        }
        if (justificacion.isEmpty()) {
            throw new IllegalArgumentException("Falta la justificación médica");
        }

        Integer pacienteExiste = jdbc.queryForObject(
                "SELECT COUNT(*) FROM paciente WHERE run_p = ?",
                Integer.class,
                pacienteRun
        );
        if (pacienteExiste == null || pacienteExiste == 0) {
            throw new IllegalArgumentException("Paciente no encontrado");
        }

        Integer rol = jdbc.query(
                "SELECT rol_id_rol FROM empleados WHERE run = ?",
                rs -> rs.next() ? rs.getInt(1) : null,
                empleadoRun
        );
        if (rol == null) {
            throw new IllegalArgumentException("Empleado no encontrado");
        }

        jdbc.update("INSERT INTO empleados_rol (rol_id_rol, empleados_run) VALUES (?, ?) "
                + "ON CONFLICT DO NOTHING", rol, empleadoRun);

        Map<String, Object> item = buscarStock(req.stockProtesisIdItem());
        int stock = item.get("stock") == null ? 0 : ((Number) item.get("stock")).intValue();
        if (stock <= 0) {
            throw new IllegalStateException("No hay stock disponible para este modelo");
        }

        Integer clinicaId = item.get("clinica_id_clinica") == null
                ? null
                : ((Number) item.get("clinica_id_clinica")).intValue();
        if (clinicaId == null) {
            throw new IllegalStateException("El modelo no tiene clínica asociada");
        }

        Integer duplicadas = jdbc.queryForObject("""
                SELECT COUNT(*) FROM solicitud s
                LEFT JOIN protesis p ON p.solicitud_id_solicitud = s.id_solicitud
                WHERE s.paciente_run_p = ?
                  AND s.stock_protesis_id_item = ?
                  AND p.solicitud_id_solicitud IS NULL
                """, Integer.class, pacienteRun, req.stockProtesisIdItem());
        if (duplicadas != null && duplicadas > 0) {
            throw new IllegalStateException("Ya existe una solicitud pendiente para este paciente y modelo");
        }

        Integer idSolicitud = jdbc.queryForObject("""
                INSERT INTO solicitud
                    (descripcion, empleados_run, paciente_run_p, clinica_id_clinica,
                     empleados_rol_rol_id_rol, empleados_rol_empleados_run, empleados_run2,
                     stock_protesis_id_item)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id_solicitud
                """, Integer.class,
                justificacion,
                empleadoRun,
                pacienteRun,
                clinicaId,
                rol,
                empleadoRun,
                empleadoRun,
                req.stockProtesisIdItem()
        );

        return cargarSolicitud(idSolicitud);
    }

    @Transactional
    public Map<String, Object> aprobar(Integer idSolicitud) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id_solicitud, paciente_run_p, stock_protesis_id_item
                FROM solicitud
                WHERE id_solicitud = ?
                FOR UPDATE
                """, idSolicitud);

        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Solicitud no encontrada");
        }

        Map<String, Object> solicitud = rows.get(0);
        Integer itemId = solicitud.get("stock_protesis_id_item") == null
                ? null
                : ((Number) solicitud.get("stock_protesis_id_item")).intValue();
        if (itemId == null) {
            throw new IllegalStateException("La solicitud no tiene un modelo de prótesis asociado");
        }

        Integer yaVinculada = jdbc.queryForObject(
                "SELECT COUNT(*) FROM protesis WHERE solicitud_id_solicitud = ? OR solicitud_id_solicitud1 = ?",
                Integer.class,
                idSolicitud,
                idSolicitud
        );
        if (yaVinculada != null && yaVinculada > 0) {
            throw new IllegalStateException("La solicitud ya fue aprobada");
        }

        int stockActualizado = jdbc.update(
                "UPDATE stock_protesis SET stock = stock - 1 WHERE id_item = ? AND stock > 0",
                itemId
        );
        if (stockActualizado == 0) {
            throw new IllegalStateException("No hay stock disponible para este modelo");
        }

        jdbc.update("""
                INSERT INTO protesis
                    (solicitud_id_solicitud, id_protesis, paciente_run_p,
                     stock_protesis_id_item, solicitud_id_solicitud1)
                VALUES (?, ?, ?, ?, ?)
                """,
                idSolicitud,
                idSolicitud,
                solicitud.get("paciente_run_p"),
                itemId,
                idSolicitud
        );

        return cargarProtesis(idSolicitud);
    }

    @Transactional
    public void rechazar(Integer idSolicitud) {
        Integer yaVinculada = jdbc.queryForObject(
                "SELECT COUNT(*) FROM protesis WHERE solicitud_id_solicitud = ? OR solicitud_id_solicitud1 = ?",
                Integer.class,
                idSolicitud,
                idSolicitud
        );
        if (yaVinculada != null && yaVinculada > 0) {
            throw new IllegalStateException("La solicitud ya fue aprobada y no puede rechazarse");
        }

        int eliminadas = jdbc.update("DELETE FROM solicitud WHERE id_solicitud = ?", idSolicitud);
        if (eliminadas == 0) {
            throw new IllegalArgumentException("Solicitud no encontrada");
        }
    }

    private Map<String, Object> buscarStock(Integer idItem) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id_item, nombre, stock, clinica_id_clinica FROM stock_protesis WHERE id_item = ?",
                idItem
        );
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Modelo de prótesis no encontrado");
        }
        return rows.get(0);
    }

    private Map<String, Object> cargarSolicitud(Integer idSolicitud) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT s.id_solicitud, s.paciente_run_p, s.descripcion, s.stock_protesis_id_item,
                       COALESCE(st.nombre, 'Sin modelo') AS modelo,
                       p.nombre AS paciente_nombre, p.apellido_paterno, p.apellido_materno
                FROM solicitud s
                JOIN paciente p ON p.run_p = s.paciente_run_p
                LEFT JOIN stock_protesis st ON st.id_item = s.stock_protesis_id_item
                WHERE s.id_solicitud = ?
                """, idSolicitud);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Solicitud no encontrada");
        }
        return toSolicitud(rows.get(0));
    }

    private Map<String, Object> cargarProtesis(Integer idSolicitud) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT pr.solicitud_id_solicitud, pr.id_protesis, pr.paciente_run_p,
                       COALESCE(st.nombre, 'Sin modelo') AS modelo,
                       p.nombre AS paciente_nombre, p.apellido_paterno, p.apellido_materno
                FROM protesis pr
                JOIN paciente p ON p.run_p = pr.paciente_run_p
                LEFT JOIN stock_protesis st ON st.id_item = pr.stock_protesis_id_item
                WHERE pr.solicitud_id_solicitud = ?
                """, idSolicitud);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Prótesis no encontrada");
        }
        return toProtesis(rows.get(0));
    }

    private Map<String, Object> toSolicitud(Map<String, Object> row) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("idSolicitud", row.get("id_solicitud"));
        dto.put("pacienteRunP", row.get("paciente_run_p"));
        dto.put("pacienteNombre", nombrePaciente(row));
        dto.put("modelo", row.get("modelo"));
        dto.put("justificacion", row.get("descripcion"));
        dto.put("stockProtesisIdItem", row.get("stock_protesis_id_item"));
        dto.put("costo", costo(String.valueOf(row.get("modelo"))));
        return dto;
    }

    private Map<String, Object> toProtesis(Map<String, Object> row) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("idSolicitud", row.get("solicitud_id_solicitud"));
        dto.put("idProtesis", row.get("id_protesis"));
        dto.put("pacienteRunP", row.get("paciente_run_p"));
        dto.put("pacienteNombre", nombrePaciente(row));
        dto.put("modelo", row.get("modelo"));
        dto.put("costo", costo(String.valueOf(row.get("modelo"))));
        return dto;
    }

    private String nombrePaciente(Map<String, Object> row) {
        return String.join(" ",
                String.valueOf(row.getOrDefault("paciente_nombre", "")),
                String.valueOf(row.getOrDefault("apellido_paterno", "")),
                String.valueOf(row.getOrDefault("apellido_materno", ""))
        ).replaceAll("\\s+", " ").trim();
    }

    private String costo(String modelo) {
        String valor = modelo == null ? "" : modelo.toLowerCase(Locale.ROOT);
        if (valor.contains("rx-7")) {
            return "$4.500.000";
        }
        if (valor.contains("titan")) {
            return "$5.200.000";
        }
        return "$2.800.000";
    }

    private String norm(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
    }
}
