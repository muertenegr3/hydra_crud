package com.example.hydra_Crud.app.Service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.net.URI;
import java.util.Optional;

@Service
public class S3ReporteSnapshotReader implements ReporteSnapshotReader {

    @Value("${supabase.s3.endpoint:}") private String endpoint;
    @Value("${supabase.s3.region:us-west-2}") private String region;
    @Value("${supabase.s3.access-key:}") private String accessKey;
    @Value("${supabase.s3.secret-key:}") private String secretKey;
    @Value("${supabase.bucket:Pacientes}") private String bucket;

    @Override
    public boolean configurado() {
        return texto(endpoint) && texto(accessKey) && texto(secretKey) && texto(bucket);
    }

    @Override
    public boolean existe(String key) {
        if (!configurado() || key == null || key.isBlank()) {
            return false;
        }
        try (S3Client s3 = getS3Client()) {
            s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return true;
        } catch (NoSuchKeyException ex) {
            return false;
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return false;
            }
            throw ex;
        }
    }

    @Override
    public Optional<byte[]> descargar(String key) {
        if (!configurado() || key == null || key.isBlank()) {
            return Optional.empty();
        }
        try (S3Client s3 = getS3Client()) {
            return Optional.of(s3.getObjectAsBytes(
                    GetObjectRequest.builder().bucket(bucket).key(key).build()).asByteArray());
        } catch (NoSuchKeyException ex) {
            return Optional.empty();
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return Optional.empty();
            }
            throw ex;
        }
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

    private boolean texto(String valor) {
        return valor != null && !valor.isBlank();
    }
}
