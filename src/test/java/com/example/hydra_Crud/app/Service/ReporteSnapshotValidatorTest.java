package com.example.hydra_Crud.app.Service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReporteSnapshotValidatorTest {

    private static final LocalDate FECHA = LocalDate.of(2026, 11, 28);
    private static final String RUN_P = "run-demo";
    private static final String RUN_HASH = sha256(RUN_P);

    private FakeReader reader;
    private ReporteSnapshotValidator validator;

    @BeforeEach
    void setUp() {
        reader = new FakeReader();
        validator = new ReporteSnapshotValidator(reader, "reportes");
    }

    @Test
    void validaCorrectamenteCuandoManifestYDatosCoinciden() {
        publicarManifest(null, "OK", "OK");
        publicarDatos(1L, 2L, FECHA);

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertTrue(resultado.valido(), resultado.motivo());
        assertTrue(resultado.bpmEnSnapshot() == 1);
        assertTrue(resultado.geoEnSnapshot() == 1);
    }

    @Test
    void bloqueaSiFaltaElManifest() {
        publicarDatos(1L, 2L, FECHA);

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertFalse(resultado.valido());
        assertTrue(resultado.motivo().contains("manifest.json no existe"), resultado.motivo());
    }

    @Test
    void bloqueaSiElManifestTieneError() {
        publicarManifest("fallo al generar PDF", "OK", "OK");
        publicarDatos(1L, 2L, FECHA);

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertFalse(resultado.valido());
        assertTrue(resultado.motivo().contains("tiene error"), resultado.motivo());
    }

    @Test
    void bloqueaSiFaltaDatosJson() {
        publicarManifest(null, "OK", "OK");

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertFalse(resultado.valido());
        assertTrue(resultado.motivo().contains("datos.json no existe"), resultado.motivo());
    }

    @Test
    void bloqueaSiFaltaUnIdBpmEnElSnapshot() {
        publicarManifest(null, "OK", "OK");
        publicarDatos(99L, 2L, FECHA);

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertFalse(resultado.valido());
        assertTrue(resultado.motivo().contains("faltan IDs BPM"), resultado.motivo());
    }

    @Test
    void bloqueaSiFaltaUnIdGeoEnElSnapshot() {
        publicarManifest(null, "OK", "OK");
        publicarDatos(1L, 99L, FECHA);

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertFalse(resultado.valido());
        assertTrue(resultado.motivo().contains("faltan IDs de geolocalización"), resultado.motivo());
    }

    @Test
    void bloqueaSiDatosJsonEsDeOtraFecha() {
        publicarManifest(null, "OK", "OK");
        publicarDatos(1L, 2L, FECHA.minusDays(1));

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertFalse(resultado.valido());
        assertTrue(resultado.motivo().contains("no corresponde a la fecha"), resultado.motivo());
    }

    @Test
    void bloqueaSiElPacienteNoEstaEnElManifest() {
        publicarManifest(null, "OK", "OK", "otro-run-hash");
        publicarDatos(1L, 2L, FECHA);

        ReporteSnapshotValidator.ResultadoValidacion resultado =
                validator.validar(FECHA, RUN_P, Set.of(1L), Set.of(2L));

        assertFalse(resultado.valido());
        assertTrue(resultado.motivo().contains("paciente no encontrado"), resultado.motivo());
    }

    private void publicarManifest(String error, String bpmEstado, String geoEstado) {
        publicarManifest(error, bpmEstado, geoEstado, RUN_HASH);
    }

    private void publicarManifest(String error, String bpmEstado, String geoEstado, String runHash) {
        String json = """
                {
                  "fecha": "%s",
                  "generadoEn": "%sT02:00:00",
                  "totalPacientes": 1,
                  "reportes": [
                    {
                      "runHash": "%s",
                      "nombre": "Paciente demo",
                      "bpmKey": "reportes/diarios/%s/%s/bpm.pdf",
                      "geolocalizacionKey": "reportes/diarios/%s/%s/geolocalizacion.pdf",
                      "bpmEstado": "%s",
                      "geolocalizacionEstado": "%s",
                      "error": %s
                    }
                  ]
                }
                """.formatted(
                FECHA, FECHA, runHash, FECHA, runHash, FECHA, runHash,
                bpmEstado, geoEstado, error == null ? "null" : "\"" + error + "\"");
        reader.put("reportes/diarios/" + FECHA + "/manifest.json", json);
    }

    private void publicarDatos(Long idBpm, Long idGeo, LocalDate fechaDatos) {
        String json = """
                {
                  "version": 1,
                  "fecha": "%s",
                  "runHash": "%s",
                  "generadoEn": "%sT02:00:00",
                  "bpm": [
                    {
                      "idHistorialBpm": %d,
                      "runP": "%s",
                      "valorBpm": 72,
                      "spo2": 98,
                      "fecha": "%sT10:00:00"
                    }
                  ],
                  "geolocalizacion": [
                    {
                      "id": %d,
                      "runPaciente": "%s",
                      "fecha": "%s",
                      "hora": "10:00:00",
                      "latitud": -33.45,
                      "longitud": -70.66
                    }
                  ]
                }
                """.formatted(
                fechaDatos, RUN_HASH, fechaDatos, idBpm, RUN_P, fechaDatos,
                idGeo, RUN_P, fechaDatos);
        reader.put("reportes/diarios/" + FECHA + "/" + RUN_HASH + "/datos.json", json);
    }

    private static String sha256(String valor) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static class FakeReader implements ReporteSnapshotReader {

        private final Map<String, byte[]> objetos = new HashMap<>();
        private boolean configurado = true;

        @Override
        public boolean configurado() {
            return configurado;
        }

        @Override
        public boolean existe(String key) {
            return objetos.containsKey(key);
        }

        @Override
        public Optional<byte[]> descargar(String key) {
            return Optional.ofNullable(objetos.get(key));
        }

        void put(String key, String contenido) {
            objetos.put(key, contenido.getBytes(StandardCharsets.UTF_8));
        }
    }
}
