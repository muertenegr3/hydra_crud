package com.example.hydra_Crud.app.Service;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.hydra_Crud.app.Entity.Paciente;
import com.example.hydra_Crud.app.Entity.RecetaEmitida;
import com.example.hydra_Crud.app.Repository.PacienteRepository;
import com.example.hydra_Crud.app.Repository.RecetaEmitidaRepository;
import com.example.hydra_Crud.app.Utils.HashUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import jakarta.annotation.PostConstruct;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Service
public class RecetaEmitidaService {

    private static final Logger log = LoggerFactory.getLogger(RecetaEmitidaService.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APROBADO = "APROBADO";
    public static final String ENTREGADO = "ENTREGADO";
    public static final String ENTREGADO_INCOMPLETO = "ENTREGADO_INCOMPLETO";
    public static final String RECHAZADO = "RECHAZADO";

    private final RecetaEmitidaRepository repository;
    private final PacienteRepository pacienteRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${supabase.s3.endpoint:}") private String s3Endpoint;
    @Value("${supabase.s3.region:us-west-2}") private String s3Region;
    @Value("${supabase.s3.access-key:}") private String s3AccessKey;
    @Value("${supabase.s3.secret-key:}") private String s3SecretKey;
    @Value("${supabase.bucket:Pacientes}") private String bucket;
    @Value("${supabase.s3.presign-minutes:60}") private long presignMinutes;
    @Value("${app.web-base-url:https://hydra-web-completo.onrender.com}") private String webBaseUrl;
    @Value("${app.recetas.mail-from:no-reply@hydra.cl}") private String mailFrom;
    @Value("${app.recetas.mail-provider:auto}") private String mailProvider;
    @Value("${app.recetas.mail-api-key:${MAIL_API_KEY:}}") private String mailApiKey;
    @Value("${app.recetas.mail-api-url:${MAIL_API_URL:https://api.resend.com/emails}}") private String mailApiUrl;
    @Value("${app.recetas.gmail-client-id:}") private String gmailClientId;
    @Value("${app.recetas.gmail-client-secret:}") private String gmailClientSecret;
    @Value("${app.recetas.gmail-refresh-token:}") private String gmailRefreshToken;
    @Value("${app.recetas.gmail-token-url:https://oauth2.googleapis.com/token}") private String gmailTokenUrl;
    @Value("${app.recetas.gmail-api-url:https://gmail.googleapis.com/gmail/v1/users/me/messages/send}") private String gmailApiUrl;
    @Value("${spring.mail.host:}") private String mailHost;
    @Value("${spring.mail.port:587}") private int mailPort;
    @Value("${spring.mail.username:}") private String mailUser;
    @Value("${spring.mail.password:}") private String mailPassword;
    @Value("${spring.mail.properties.mail.smtp.auth:true}") private boolean mailAuth;
    @Value("${spring.mail.properties.mail.smtp.ssl.enable:false}") private boolean mailSsl;
    @Value("${spring.mail.properties.mail.smtp.starttls.enable:true}") private boolean mailStarttls;
    @Value("${app.security.base-url:https://hydra-arm-security.onrender.com/api/user}") private String securityBaseUrl;

    public RecetaEmitidaService(RecetaEmitidaRepository repository,
                                PacienteRepository pacienteRepository,
                                JdbcTemplate jdbcTemplate,
                                ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.repository = repository;
        this.pacienteRepository = pacienteRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.mailSenderProvider = mailSenderProvider;
    }

    /**
     * Crea la tabla si no existe. Se usa una tabla nueva para no tocar la
     * estructura historica de "recetas" (que sigue expuesta por el CRUD).
     */
    @PostConstruct
    public void inicializarEsquema() {
        try {
            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS recetas_emitidas (
                    id BIGSERIAL PRIMARY KEY,
                    token VARCHAR(64) NOT NULL UNIQUE,
                    paciente_run_hash VARCHAR(64) NOT NULL,
                    paciente_nombre VARCHAR(255) NOT NULL,
                    medico_nombre VARCHAR(255),
                    email_paciente VARCHAR(255),
                    medicamentos TEXT NOT NULL,
                    indicaciones TEXT,
                    estado VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
                    motivo_estado TEXT,
                    pdf_key VARCHAR(500),
                    email_enviado BOOLEAN NOT NULL DEFAULT FALSE,
                    creado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    actualizado_en TIMESTAMP,
                    entregado_en TIMESTAMP,
                    entregado_por VARCHAR(255)
                )
                """);
            jdbcTemplate.execute("ALTER TABLE recetas_emitidas ADD COLUMN IF NOT EXISTS motivo_estado TEXT");
            jdbcTemplate.execute("ALTER TABLE recetas_emitidas ADD COLUMN IF NOT EXISTS pdf_key VARCHAR(500)");
            jdbcTemplate.execute("ALTER TABLE recetas_emitidas ADD COLUMN IF NOT EXISTS email_enviado BOOLEAN NOT NULL DEFAULT FALSE");
            jdbcTemplate.execute("ALTER TABLE recetas_emitidas ADD COLUMN IF NOT EXISTS email_paciente VARCHAR(255)");
            jdbcTemplate.execute("ALTER TABLE recetas_emitidas ADD COLUMN IF NOT EXISTS actualizado_en TIMESTAMP");
            jdbcTemplate.execute("ALTER TABLE recetas_emitidas ADD COLUMN IF NOT EXISTS entregado_en TIMESTAMP");
            jdbcTemplate.execute("ALTER TABLE recetas_emitidas ADD COLUMN IF NOT EXISTS entregado_por VARCHAR(255)");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_recetas_emitidas_hash ON recetas_emitidas(paciente_run_hash)");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_recetas_emitidas_estado ON recetas_emitidas(estado)");
            log.info("Esquema de recetas_emitidas listo");
        } catch (Exception e) {
            log.error("No se pudo inicializar el esquema de recetas_emitidas: {}", e.getMessage());
        }
    }

    @Transactional
    public Map<String, Object> emitir(EmitirRequest req) throws Exception {
        if (req == null || req.run == null || req.run.isBlank()) {
            throw new IllegalArgumentException("Falta el RUN del paciente");
        }
        if (req.medicamentos == null || req.medicamentos.isEmpty()) {
            throw new IllegalArgumentException("La receta debe incluir al menos un medicamento");
        }
        if (req.pacienteNombre == null || req.pacienteNombre.isBlank()) {
            throw new IllegalArgumentException("Falta el nombre del paciente");
        }

        String token = UUID.randomUUID().toString().replace("-", "");
        String runHash = HashUtils.HASHEO(req.run);
        String medsJson = objectMapper.writeValueAsString(req.medicamentos);

        RecetaEmitida receta = new RecetaEmitida();
        receta.setToken(token);
        receta.setPacienteRunHash(runHash);
        receta.setPacienteNombre(req.pacienteNombre.trim());
        receta.setMedicoNombre(req.medicoNombre == null ? null : req.medicoNombre.trim());
        receta.setEmailPaciente(resolverEmailPaciente(req.email == null ? null : req.email.trim(), runHash));
        receta.setMedicamentos(medsJson);
        receta.setIndicaciones(req.indicaciones == null ? null : req.indicaciones.trim());
        receta.setEstado(PENDIENTE);
        receta.setEmailEnviado(false);
        receta.setCreadoEn(LocalDateTime.now());

        String viewerUrl = viewerUrl(token);
        byte[] qrPng = generarQr(viewerUrl);
        receta.setPdfKey("pacientes/" + runHash + "/recetas/" + token + ".pdf");

        // PDF inicial (PENDIENTE). Si S3 no esta configurado, la receta queda
        // igualmente registrada y el visor web funciona con los datos de la BD.
        byte[] pdf = generarPdf(receta, qrPng);
        boolean pdfSubido = subirPdf(receta.getPdfKey(), pdf);
        if (!pdfSubido) {
            receta.setPdfKey(null);
        }

        RecetaEmitida guardada = repository.save(receta);

        boolean emailEnviado = false;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", guardada.getId());
        response.put("token", guardada.getToken());
        response.put("estado", guardada.getEstado());
        response.put("viewerUrl", viewerUrl);
        response.put("pdfUrl", presignPdf(guardada.getPdfKey()));
        response.put("qrPngBase64", Base64.getEncoder().encodeToString(qrPng));
        response.put("emailEnviado", emailEnviado);
        response.put("mensaje", "Receta emitida. Queda pendiente de autorizaci\u00f3n; el QR se enviar\u00e1 al correo del paciente cuando sea aprobada.");
        return response;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listar(String run, String estado) {
        List<RecetaEmitida> recetas;
        if (run != null && !run.isBlank()) {
            recetas = repository.findByPacienteRunHashOrderByCreadoEnDesc(HashUtils.HASHEO(run));
        } else if (estado != null && !estado.isBlank()) {
            recetas = repository.findByEstadoOrderByCreadoEnAsc(estado.toUpperCase(Locale.ROOT));
        } else {
            recetas = repository.findAllByOrderByCreadoEnDesc();
        }
        List<Map<String, Object>> salida = new ArrayList<>();
        for (RecetaEmitida r : recetas) {
            if (estado != null && !estado.isBlank() && run != null && !run.isBlank()
                    && !estado.equalsIgnoreCase(r.getEstado())) {
                continue;
            }
            salida.add(toDto(r, true));
        }
        return salida;
    }

    /**
     * Vista publica mediante el token del QR.
     * Si la receta fue rechazada no se entregan medicamentos ni PDF: el QR
     * queda bloqueado y solo se informa el estado.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> obtenerPorToken(String token) {
        RecetaEmitida receta = repository.findByToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Receta no encontrada"));

        if (RECHAZADO.equals(receta.getEstado())) {
            Map<String, Object> bloqueada = new LinkedHashMap<>();
            bloqueada.put("bloqueada", true);
            bloqueada.put("estado", receta.getEstado());
            bloqueada.put("motivo", receta.getMotivoEstado());
            bloqueada.put("mensaje", "Esta receta fue rechazada. El QR se encuentra bloqueado.");
            return bloqueada;
        }

        Map<String, Object> dto = toDto(receta, true);
        dto.put("bloqueada", false);
        return dto;
    }

    @Transactional
    public Map<String, Object> cambiarEstado(Long id, String nuevoEstado, String motivo, String autorizador) throws Exception {
        RecetaEmitida receta = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Receta no encontrada"));

        String estadoActual = receta.getEstado();
        if (!PENDIENTE.equals(estadoActual) && !APROBADO.equals(estadoActual)) {
            throw new IllegalStateException("La receta ya tiene estado " + estadoActual);
        }

        String estado = nuevoEstado == null ? "" : nuevoEstado.trim().toUpperCase(Locale.ROOT);
        if (!APROBADO.equals(estado) && !ENTREGADO.equals(estado)
                && !ENTREGADO_INCOMPLETO.equals(estado) && !RECHAZADO.equals(estado)) {
            throw new IllegalArgumentException("Estado invalido. Use APROBADO, ENTREGADO, ENTREGADO_INCOMPLETO o RECHAZADO");
        }

        boolean transicionValida =
                (PENDIENTE.equals(estadoActual) && (APROBADO.equals(estado) || ENTREGADO.equals(estado)
                        || ENTREGADO_INCOMPLETO.equals(estado) || RECHAZADO.equals(estado)))
                || (APROBADO.equals(estadoActual) && (ENTREGADO.equals(estado)
                        || ENTREGADO_INCOMPLETO.equals(estado) || RECHAZADO.equals(estado)));
        if (!transicionValida) {
            throw new IllegalStateException("Transicion no permitida: " + estadoActual + " -> " + estado);
        }

        String motivoLimpio = motivo == null ? null : motivo.trim();
        if (ENTREGADO_INCOMPLETO.equals(estado) && (motivoLimpio == null || motivoLimpio.isBlank())) {
            throw new IllegalArgumentException("Debe indicar el motivo de la entrega incompleta");
        }
        if (RECHAZADO.equals(estado) && (motivoLimpio == null || motivoLimpio.isBlank())) {
            throw new IllegalArgumentException("Debe indicar el motivo del rechazo");
        }
        if (APROBADO.equals(estado) || ENTREGADO.equals(estado)) {
            motivoLimpio = null;
        }

        receta.setEstado(estado);
        receta.setMotivoEstado(motivoLimpio);
        receta.setActualizadoEn(LocalDateTime.now());
        receta.setEntregadoEn(ENTREGADO.equals(estado) || ENTREGADO_INCOMPLETO.equals(estado)
                ? LocalDateTime.now()
                : null);
        receta.setEntregadoPor(autorizador == null ? null : autorizador.trim());

        String viewerUrl = viewerUrl(receta.getToken());
        byte[] qrPng = generarQr(viewerUrl);

        // Regeneramos el PDF para que el estado quede estampado en el documento.
        if (receta.getPdfKey() != null) {
            try {
                byte[] pdf = generarPdf(receta, qrPng);
                subirPdf(receta.getPdfKey(), pdf);
            } catch (Exception e) {
                log.warn("No se pudo regenerar el PDF de la receta {}: {}", receta.getToken(), e.getMessage());
            }
        }

        boolean emailEnviado = false;
        if (APROBADO.equals(estado)) {
            String emailDestino = resolverEmailPaciente(receta.getEmailPaciente(), receta.getPacienteRunHash());
            if (emailValido(emailDestino) && !emailDestino.equals(receta.getEmailPaciente())) {
                receta.setEmailPaciente(emailDestino);
            }
            RecetaEmitida guardada = repository.save(receta);
            emailEnviado = enviarCorreo(guardada, emailDestino, viewerUrl, qrPng);
            if (emailEnviado) {
                guardada.setEmailEnviado(true);
                guardada = repository.save(guardada);
            }
            Map<String, Object> dto = toDto(guardada, true);
            dto.put("mensaje", emailEnviado
                    ? "Receta aprobada y QR enviado al correo del paciente."
                    : "Receta aprobada. No se pudo enviar el correo (revise la configuracion de correo).");
            dto.put("emailEnviado", emailEnviado || guardada.isEmailEnviado());
            return dto;
        }

        RecetaEmitida guardada = repository.save(receta);

        Map<String, Object> dto = toDto(guardada, true);
        dto.put("mensaje", mensajeEstado(estado));
        dto.put("emailEnviado", guardada.isEmailEnviado());
        return dto;
    }

    private String mensajeEstado(String estado) {
        return switch (estado) {
            case APROBADO -> "Receta aprobada por el autorizador.";
            case ENTREGADO -> "Receta marcada como entregada.";
            case ENTREGADO_INCOMPLETO -> "Receta marcada como entregada incompleta.";
            case RECHAZADO -> "Receta rechazada. Su QR quedo bloqueado.";
            default -> "Estado actualizado.";
        };
    }

    private Map<String, Object> toDto(RecetaEmitida r, boolean incluirPdf) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", r.getId());
        dto.put("token", r.getToken());
        dto.put("pacienteNombre", r.getPacienteNombre());
        dto.put("medicoNombre", r.getMedicoNombre());
        dto.put("medicamentos", parseMedicamentos(r.getMedicamentos()));
        dto.put("indicaciones", r.getIndicaciones());
        dto.put("estado", r.getEstado());
        dto.put("motivo", r.getMotivoEstado());
        dto.put("creadoEn", r.getCreadoEn());
        dto.put("entregadoEn", r.getEntregadoEn());
        dto.put("entregadoPor", r.getEntregadoPor());
        dto.put("emailEnviado", r.isEmailEnviado());
        dto.put("viewerUrl", viewerUrl(r.getToken()));
        dto.put("pdfUrl", incluirPdf && !RECHAZADO.equals(r.getEstado())
                ? presignPdf(r.getPdfKey())
                : null);
        return dto;
    }

    private List<Map<String, String>> parseMedicamentos(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Map<String, String>> meds = objectMapper.readValue(json, new TypeReference<>() {});
            return meds == null ? List.of() : meds;
        } catch (Exception e) {
            log.warn("No se pudo parsear medicamentos: {}", e.getMessage());
            return List.of();
        }
    }

    private String viewerUrl(String token) {
        String base = webBaseUrl == null ? "" : webBaseUrl.trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/receta/?token=" + token;
    }

    private byte[] generarQr(String contenido) throws Exception {
        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix matrix = writer.encode(contenido, BarcodeFormat.QR_CODE, 360, 360);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return out.toByteArray();
    }

    private byte[] generarPdf(RecetaEmitida receta, byte[] qrPng) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.LETTER, 45, 45, 45, 45);
        PdfWriter.getInstance(document, out);
        document.open();

        Font titulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20);
        Font subtitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
        Font normal = FontFactory.getFont(FontFactory.HELVETICA, 10);
        Font pequena = FontFactory.getFont(FontFactory.HELVETICA, 8);

        Paragraph marca = new Paragraph("HYDRA", titulo);
        marca.setAlignment(Element.ALIGN_CENTER);
        document.add(marca);

        Paragraph plataforma = new Paragraph("Plataforma de Telemetria Clinica", pequena);
        plataforma.setAlignment(Element.ALIGN_CENTER);
        document.add(plataforma);

        Paragraph tituloReceta = new Paragraph("RECETA MEDICA", subtitulo);
        tituloReceta.setSpacingBefore(18);
        tituloReceta.setSpacingAfter(14);
        document.add(tituloReceta);

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        PdfPTable datos = new PdfPTable(2);
        datos.setWidthPercentage(100);
        datos.setWidths(new float[]{1, 2});
        addCell(datos, "Paciente", true, normal);
        addCell(datos, receta.getPacienteNombre(), false, normal);
        addCell(datos, "Fecha de emision", true, normal);
        addCell(datos, receta.getCreadoEn() == null ? "" : receta.getCreadoEn().format(fmt), false, normal);
        addCell(datos, "Medico", true, normal);
        addCell(datos, receta.getMedicoNombre() == null ? "No informado" : receta.getMedicoNombre(), false, normal);
        addCell(datos, "Estado", true, normal);
        addCell(datos, estadoLegible(receta.getEstado()), false, normal);
        document.add(datos);

        Paragraph medsTitulo = new Paragraph("Medicamentos", subtitulo);
        medsTitulo.setSpacingBefore(20);
        medsTitulo.setSpacingAfter(8);
        document.add(medsTitulo);

        PdfPTable tabla = new PdfPTable(2);
        tabla.setWidthPercentage(100);
        tabla.setWidths(new float[]{2, 2});
        addCell(tabla, "Medicamento / Compuesto", true, normal);
        addCell(tabla, "Frecuencia y dosis", true, normal);
        for (Map<String, String> med : parseMedicamentos(receta.getMedicamentos())) {
            addCell(tabla, med.getOrDefault("medicamento", ""), false, normal);
            addCell(tabla, med.getOrDefault("dosis", ""), false, normal);
        }
        document.add(tabla);

        if (receta.getIndicaciones() != null && !receta.getIndicaciones().isBlank()) {
            Paragraph indicaciones = new Paragraph("Indicaciones: " + receta.getIndicaciones(), normal);
            indicaciones.setSpacingBefore(18);
            document.add(indicaciones);
        }

        if (receta.getMotivoEstado() != null && !receta.getMotivoEstado().isBlank()) {
            Paragraph motivo = new Paragraph("Observacion: " + receta.getMotivoEstado(), normal);
            motivo.setSpacingBefore(12);
            document.add(motivo);
        }

        if (RECHAZADO.equals(receta.getEstado())) {
            Paragraph bloqueo = new Paragraph("RECETA RECHAZADA - QR BLOQUEADO", subtitulo);
            bloqueo.setSpacingBefore(18);
            document.add(bloqueo);
        }

        Image qr = Image.getInstance(qrPng);
        qr.scaleToFit(120, 120);
        qr.setAlignment(Element.ALIGN_CENTER);
        document.add(qr);

        Paragraph pie = new Paragraph("Escanee el QR para consultar el estado de esta receta en la web.", pequena);
        pie.setAlignment(Element.ALIGN_CENTER);
        document.add(pie);

        document.close();
        return out.toByteArray();
    }

    private void addCell(PdfPTable table, String texto, boolean cabecera, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(texto == null ? "" : texto, font));
        cell.setPadding(6);
        if (cabecera) {
            cell.setBackgroundColor(new java.awt.Color(238, 242, 249));
        }
        table.addCell(cell);
    }

    private String estadoLegible(String estado) {
        return switch (estado) {
            case APROBADO -> "APROBADO";
            case ENTREGADO -> "ENTREGADO";
            case ENTREGADO_INCOMPLETO -> "ENTREGADO INCOMPLETO";
            case RECHAZADO -> "RECHAZADO";
            default -> "PENDIENTE DE AUTORIZACI\u00d3N";
        };
    }

    private boolean subirPdf(String key, byte[] contenido) {
        if (key == null || s3Endpoint == null || s3Endpoint.isBlank()
                || s3AccessKey == null || s3AccessKey.isBlank()) {
            log.warn("S3 no configurado; la receta se guarda solo en la base de datos");
            return false;
        }
        try (S3Client s3 = S3Client.builder()
                .endpointOverride(URI.create(s3Endpoint))
                .region(Region.of(s3Region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3AccessKey, s3SecretKey)))
                .forcePathStyle(true)
                .build()) {
            s3.putObject(PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .contentType("application/pdf")
                    .build(), RequestBody.fromBytes(contenido));
            return true;
        } catch (Exception e) {
            log.error("Error subiendo PDF de receta a S3: {}", e.getMessage());
            return false;
        }
    }

    private String presignPdf(String key) {
        if (key == null || key.isBlank() || s3Endpoint == null || s3Endpoint.isBlank()) {
            return null;
        }
        try {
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
                        .responseContentDisposition("inline; filename=\"receta.pdf\"")
                        .build();
                return presigner.presignGetObject(GetObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofMinutes(presignMinutes))
                        .getObjectRequest(get)
                        .build()).url().toString();
            }
        } catch (Exception e) {
            log.error("Error firmando URL del PDF de receta: {}", e.getMessage());
            return null;
        }
    }

    private boolean enviarCorreo(RecetaEmitida receta, String email, String viewerUrl, byte[] qrPng) {
        String correo = normalizarCorreo(email);
        if (correo == null) {
            log.warn("Correo de paciente ausente; no se envia el QR de la receta");
            return false;
        }
        if (!emailValido(correo)) {
            log.warn("Correo de paciente con formato invalido; no se envia el QR de la receta");
            return false;
        }
        String proveedor = mailProvider == null ? "auto" : mailProvider.trim().toLowerCase(Locale.ROOT);
        if ("gmail".equals(proveedor) || ("auto".equals(proveedor) && gmailConfigurado())) {
            if (!gmailConfigurado()) {
                log.warn("Gmail API seleccionada pero faltan GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET o GMAIL_REFRESH_TOKEN");
                return false;
            }
            return enviarCorreoGmailApi(receta, correo, viewerUrl, qrPng);
        }
        if ("resend".equals(proveedor) || ("auto".equals(proveedor) && mailApiKey != null && !mailApiKey.isBlank())) {
            if (mailApiKey == null || mailApiKey.isBlank()) {
                log.warn("Resend seleccionado pero falta MAIL_API_KEY");
                return false;
            }
            return enviarCorreoApi(receta, correo, viewerUrl, qrPng);
        }
        if (!"auto".equals(proveedor) && !"smtp".equals(proveedor)) {
            log.warn("Proveedor de correo no soportado: {}", proveedor);
            return false;
        }
        boolean hostOk = mailHost != null && !mailHost.isBlank();
        boolean userOk = mailUser != null && !mailUser.isBlank();
        boolean passOk = mailPassword != null && !mailPassword.isBlank();
        if (!hostOk || (mailAuth && (!userOk || !passOk))) {
            log.warn("SMTP incompleto: hostConfigured={} port={} auth={} userConfigured={} passConfigured={} ssl={} starttls={}",
                    hostOk, mailPort, mailAuth, userOk, passOk, mailSsl, mailStarttls);
            return false;
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("JavaMailSender no configurado; no se envia el QR de la receta (host={} port={})", mailHost, mailPort);
            return false;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(correo);
            helper.setSubject(asuntoCorreo(receta));
            helper.setText(htmlCorreo(receta, viewerUrl), true);
            helper.addInline("qrHydra", new ByteArrayResource(qrPng), "image/png");
            sender.send(message);
            return true;
        } catch (Exception e) {
            log.error("Error enviando correo de receta: host={} port={} auth={} ssl={} starttls={} errorType={} error={}",
                    mailHost, mailPort, mailAuth, mailSsl, mailStarttls, e.getClass().getSimpleName(), e.getMessage());
            return false;
        }
    }

    private boolean gmailConfigurado() {
        return gmailClientId != null && !gmailClientId.isBlank()
                && gmailClientSecret != null && !gmailClientSecret.isBlank()
                && gmailRefreshToken != null && !gmailRefreshToken.isBlank();
    }

    private boolean enviarCorreoGmailApi(RecetaEmitida receta, String correo, String viewerUrl, byte[] qrPng) {
        try {
            String accessToken = obtenerTokenGmail();
            byte[] raw = construirMensajeMime(receta, correo, viewerUrl, qrPng);
            String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            Map<String, Object> payload = Map.of("raw", encoded);

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(gmailApiUrl))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return true;
            }
            log.error("Error enviando correo de receta via Gmail API: status={} respuesta={}",
                    response.statusCode(), recortar(response.body()));
            return false;
        } catch (Exception e) {
            log.error("Error enviando correo de receta via Gmail API: errorType={} error={}",
                    e.getClass().getSimpleName(), e.getMessage());
            return false;
        }
    }

    private String obtenerTokenGmail() throws Exception {
        String body = "client_id=" + URLEncoder.encode(gmailClientId, StandardCharsets.UTF_8)
                + "&client_secret=" + URLEncoder.encode(gmailClientSecret, StandardCharsets.UTF_8)
                + "&refresh_token=" + URLEncoder.encode(gmailRefreshToken, StandardCharsets.UTF_8)
                + "&grant_type=refresh_token";

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(gmailTokenUrl))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = client.send(
                request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Gmail token HTTP " + response.statusCode() + ": " + recortar(response.body()));
        }
        Map<String, Object> data = objectMapper.readValue(response.body(), new TypeReference<>() {});
        Object token = data.get("access_token");
        if (token == null || String.valueOf(token).isBlank()) {
            throw new IllegalStateException("Gmail token sin access_token");
        }
        return String.valueOf(token);
    }

    private byte[] construirMensajeMime(RecetaEmitida receta, String correo, String viewerUrl, byte[] qrPng) throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(mailFrom);
        helper.setTo(correo);
        helper.setSubject(asuntoCorreo(receta));
        helper.setText(htmlCorreo(receta, viewerUrl), true);
        helper.addInline("qrHydra", new ByteArrayResource(qrPng), "image/png");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        message.writeTo(out);
        return out.toByteArray();
    }

    private boolean enviarCorreoApi(RecetaEmitida receta, String correo, String viewerUrl, byte[] qrPng) {
        try {
            Map<String, Object> adjunto = new LinkedHashMap<>();
            adjunto.put("filename", "receta-qr.png");
            adjunto.put("content", Base64.getEncoder().encodeToString(qrPng));
            adjunto.put("content_type", "image/png");
            adjunto.put("content_id", "qrHydra");

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("from", mailFrom);
            payload.put("to", List.of(correo));
            payload.put("subject", asuntoCorreo(receta));
            payload.put("html", htmlCorreo(receta, viewerUrl));
            payload.put("attachments", List.of(adjunto));

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(mailApiUrl))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + mailApiKey.trim())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return true;
            }
            log.error("Error enviando correo de receta via API: url={} status={} respuesta={}",
                    mailApiUrl, response.statusCode(), recortar(response.body()));
            return false;
        } catch (Exception e) {
            log.error("Error enviando correo de receta via API: url={} errorType={} error={}",
                    mailApiUrl, e.getClass().getSimpleName(), e.getMessage());
            return false;
        }
    }

    private String asuntoCorreo(RecetaEmitida receta) {
        return APROBADO.equals(receta.getEstado())
                ? "Hydra - Receta medica aprobada"
                : "Hydra - Receta medica emitida";
    }

    private String htmlCorreo(RecetaEmitida receta, String viewerUrl) {
        boolean aprobada = APROBADO.equals(receta.getEstado());
        String titulo = aprobada ? "Receta medica aprobada" : "Receta medica emitida";
        String descripcion = aprobada
                ? "Su receta fue aprobada por el Autorizador. Ya puede verla en linea y revisar su estado con el siguiente enlace:"
                : "Su receta fue emitida y queda pendiente de autorizacion. Puede verla en linea con el siguiente enlace:";
        return """
            <div style="font-family:Arial,sans-serif;color:#1e293b">
              <h2 style="color:#2563eb">%s</h2>
              <p>Hola <b>%s</b>,</p>
              <p>%s</p>
              <p><a href="%s" style="color:#2563eb">%s</a></p>
              <p><b>Estado actual:</b> %s</p>
              <p>Tambien puede escanear este codigo QR:</p>
              <p><img src="cid:qrHydra" alt="QR de la receta" style="width:220px;height:220px"></p>
              <p style="font-size:12px;color:#64748b">Si la receta es rechazada, el QR dejara de mostrar su contenido.</p>
            </div>
            """.formatted(titulo, receta.getPacienteNombre(), descripcion,
                    viewerUrl, viewerUrl, estadoLegible(receta.getEstado()));
    }

    private String recortar(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.length() > 500 ? texto.substring(0, 500) : texto;
    }

    private String normalizarCorreo(String valor) {
        if (valor == null) return null;
        String limpio = valor.trim();
        if (limpio.isEmpty() || "null".equalsIgnoreCase(limpio)) return null;
        return limpio;
    }

    private boolean emailValido(String valor) {
        String correo = normalizarCorreo(valor);
        return correo != null && correo.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    }

    private String resolverEmailPaciente(String emailActual, String pacienteRunHash) {
        String directo = normalizarCorreo(emailActual);
        if (emailValido(directo)) return directo;
        if (pacienteRunHash == null || pacienteRunHash.isBlank()) return null;
        try {
            for (Paciente paciente : pacienteRepository.findAll()) {
                String runDescifrado = descifrarDato(paciente.getRunP());
                runDescifrado = normalizarCorreo(runDescifrado);
                if (runDescifrado == null || runDescifrado.startsWith("Error")) continue;
                String hash = HashUtils.HASHEO(runDescifrado);
                if (!pacienteRunHash.equalsIgnoreCase(hash)) continue;
                String correo = descifrarDato(paciente.getCorreo());
                correo = normalizarCorreo(correo);
                if (correo == null || correo.startsWith("Error") || "Sin registro".equalsIgnoreCase(correo)) return null;
                return emailValido(correo) ? correo : null;
            }
        } catch (Exception e) {
            log.warn("No se pudo resolver correo del paciente desde BD: {}", e.getMessage());
        }
        return null;
    }

    private String descifrarDato(String valor) {
        String limpio = normalizarCorreo(valor);
        if (limpio == null) return null;
        if (limpio.length() < 15) return limpio;
        String base = securityBaseUrl == null ? "" : securityBaseUrl.trim();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String url = base + "/cripto/decrypt?codigo=" + URLEncoder.encode(limpio, StandardCharsets.UTF_8);
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                String body = normalizarCorreo(response.body());
                return body == null ? null : body;
            }
            log.warn("No se pudo descifrar dato para correo paciente: HTTP {}", response.statusCode());
            return null;
        } catch (Exception e) {
            log.warn("No se pudo descifrar dato para correo paciente: {}", e.getMessage());
            return null;
        }
    }

    // ── DTOs ─────────────────────────────────────────────────────────────

    public static class EmitirRequest {
        public String run;
        public String pacienteNombre;
        public String email;
        public String medicoNombre;
        public List<Medicamento> medicamentos;
        public String indicaciones;
    }

    public static class Medicamento {
        public String medicamento;
        public String dosis;
    }

    public static class CambiarEstadoRequest {
        public String estado;
        public String motivo;
        public String autorizador;
    }
}
