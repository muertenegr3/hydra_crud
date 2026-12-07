package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.net.URI;
import java.time.Duration;

@Service
public class SiniestroStorageService {

    private static final Logger log = LoggerFactory.getLogger(SiniestroStorageService.class);

    @Value("${supabase.s3.endpoint:}")
    private String s3Endpoint;

    @Value("${supabase.s3.region:us-west-2}")
    private String s3Region;

    @Value("${supabase.s3.access-key:}")
    private String s3AccessKey;

    @Value("${supabase.s3.secret-key:}")
    private String s3SecretKey;

    @Value("${supabase.siniestros.bucket:Siniestros}")
    private String bucket;

    @Value("${supabase.s3.presign-minutes:60}")
    private long presignMinutes;

    public boolean configurado() {
        return !estaVacio(s3Endpoint) && !estaVacio(s3AccessKey) && !estaVacio(s3SecretKey);
    }

    public void subir(String key, byte[] contenido, String contentType) {
        if (!configurado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Supabase Storage no esta configurado en el servidor.");
        }
        try (S3Client s3 = crearCliente()) {
            asegurarBucket(s3);
            s3.putObject(PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .contentType(contentType)
                    .build(), RequestBody.fromBytes(contenido));
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error subiendo imagen de siniestro a Supabase Storage: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "No se pudo guardar la imagen del siniestro.");
        }
    }

    public String presign(String key) {
        if (estaVacio(key) || !configurado()) {
            return null;
        }
        try (S3Presigner presigner = S3Presigner.builder()
                .endpointOverride(URI.create(s3Endpoint))
                .region(Region.of(s3Region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3AccessKey, s3SecretKey)))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .build()) {
            GetObjectRequest get = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .responseContentDisposition("inline")
                    .build();
            return presigner.presignGetObject(GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofMinutes(presignMinutes))
                    .getObjectRequest(get)
                    .build()).url().toString();
        } catch (Exception e) {
            log.warn("Error firmando URL de imagen de siniestro: {}", e.getMessage());
            return null;
        }
    }

    private void asegurarBucket(S3Client s3) {
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (NoSuchBucketException e) {
            s3.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        }
    }

    private S3Client crearCliente() {
        return S3Client.builder()
                .endpointOverride(URI.create(s3Endpoint))
                .region(Region.of(s3Region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3AccessKey, s3SecretKey)))
                .forcePathStyle(true)
                .build();
    }

    private boolean estaVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
