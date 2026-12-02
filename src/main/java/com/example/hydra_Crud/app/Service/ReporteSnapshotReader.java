package com.example.hydra_Crud.app.Service;

import java.util.Optional;

/**
 * Lectura de los snapshots que genera la API de automatización en Supabase Storage.
 * Se abstrae para poder probar la validación sin credenciales reales.
 */
public interface ReporteSnapshotReader {

    boolean configurado();

    boolean existe(String key);

    Optional<byte[]> descargar(String key);
}
