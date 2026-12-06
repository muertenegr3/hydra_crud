package com.example.hydra_Crud.app.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Guarda un respaldo completo de una tabla en S3 y lo verifica leyendo el
 * objeto recien subido. La purga no debe borrar filas si este paso falla.
 */
@Service
public class PurgaBackupService {

    private static final Logger log = LoggerFactory.getLogger(PurgaBackupService.class);

    @Value("${supabase.s3.endpoint:}") private String endpoint;
    @Value("${supabase.s3.region:us-west-2}") private String region;
    @Value("${supabase.s3.access-key:}") private String accessKey;
    @Value("${supabase.s3.secret-key:}") private String secretKey;
    @Value("${supabase.bucket:Pacientes}") private String bucket;

    public Backup archivar(String key, byte[] payload) {
        if (!configurado()) {
            throw new IllegalStateException("S3 no configurado; no se puede respaldar la purga");
        }
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("La ruta del respaldo esta vacia");
        }
        if (payload == null) {
            throw new IllegalArgumentException("El contenido del respaldo esta vacio");
        }

        String sha256 = sha256(payload);
        try (S3Client s3 = getS3Client()) {
            s3.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType("application/json")
                            .build(),
                    RequestBody.fromBytes(payload));

            HeadObjectResponse head = s3.headObject(
                    HeadObjectRequest.builder().bucket(bucket).key(key).build());
            if (head.contentLength() == null || head.contentLength() != payload.length) {
                throw new IllegalStateException(
                        "El respaldo tiene un tamano distinto al esperado: " + key);
            }

            byte[] descargado = s3.getObjectAsBytes(
                    GetObjectRequest.builder().bucket(bucket).key(key).build()).asByteArray();
            String shaDescargado = sha256(descargado);
            if (!sha256.equals(shaDescargado)) {
                throw new IllegalStateException(
                        "El respaldo no coincide con el contenido subido: " + key);
            }

            log.info("Respaldo de purga archivado y verificado: {} ({} bytes)", key, payload.length);
            return new Backup(key, sha256, payload.length);
        }
    }

    static String sha256(byte[] payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(payload));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private boolean configurado() {
        return texto(endpoint) && texto(accessKey) && texto(secretKey) && texto(bucket);
    }

    private boolean texto(String valor) {
        return valor != null && !valor.isBlank();
    }

    private S3Client getS3Client() {
        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .forcePathStyle(true)
                .build();
    }

    public record Backup(String key, String sha256, long bytes) {
    }
}
