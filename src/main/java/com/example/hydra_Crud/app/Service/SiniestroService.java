package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.ActualizarSiniestroRequest;
import com.example.hydra_Crud.app.Dto.SiniestroResponse;
import com.example.hydra_Crud.app.Entity.FamiliarPaciente;
import com.example.hydra_Crud.app.Entity.PlanCobertura;
import com.example.hydra_Crud.app.Entity.Siniestro;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Exception.ApiException;
import com.example.hydra_Crud.app.Repository.FamiliarPacienteRepository;
import com.example.hydra_Crud.app.Repository.PlanCoberturaRepository;
import com.example.hydra_Crud.app.Repository.SiniestroRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import com.example.hydra_Crud.app.Utils.HashUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class SiniestroService {

    private static final Logger log = LoggerFactory.getLogger(SiniestroService.class);

    private static final Set<String> TIPOS = Set.of("MANTENCION", "RUPTURA", "PERDIDA");
    private static final int MAX_FOTOS = 6;
    private static final long MAX_BYTES_POR_FOTO = 10L * 1024L * 1024L;

    private final SiniestroRepository siniestroRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PlanCoberturaRepository planCoberturaRepository;
    private final FamiliarPacienteRepository familiarPacienteRepository;
    private final SiniestroStorageService storageService;

    public SiniestroService(SiniestroRepository siniestroRepository,
            SuscripcionRepository suscripcionRepository,
            PlanCoberturaRepository planCoberturaRepository,
            FamiliarPacienteRepository familiarPacienteRepository,
            SiniestroStorageService storageService) {
        this.siniestroRepository = siniestroRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.planCoberturaRepository = planCoberturaRepository;
        this.familiarPacienteRepository = familiarPacienteRepository;
        this.storageService = storageService;
    }

    public SiniestroResponse crear(AuthUser usuario, String pacienteRunP, String tipo,
            String descripcion, Integer montoEstimadoClp, BigDecimal montoEstimadoUsd,
            List<MultipartFile> fotos) {
        String tipoNormalizado = normalizarTipo(tipo);
        if (estaVacio(descripcion)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Debes describir el siniestro.");
        }
        List<MultipartFile> archivos = archivosValidos(fotos);
        if (archivos.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Debes adjuntar al menos una foto.");
        }
        if (archivos.size() > MAX_FOTOS) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Puedes adjuntar hasta " + MAX_FOTOS + " fotos.");
        }
        if (!storageService.configurado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Supabase Storage no esta configurado en el servidor.");
        }

        String run = resolverPacienteRun(usuario, pacienteRunP);
        Suscripcion suscripcion = suscripcionRepository
                .findFirstByPacienteRunPAndEstadoInOrderByCreadoEnDesc(run, List.of("ACTIVA"))
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                        "Necesitas un plan activo para declarar un siniestro."));
        PlanCobertura cobertura = planCoberturaRepository
                .findByPlanIdPlanAndTipoAndActivoTrue(suscripcion.getPlanIdPlan(), tipoNormalizado)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "Tu plan no cubre el tipo de siniestro indicado."));

        String carpeta = "siniestros/" + HashUtils.HASHEO(run).substring(0, 32)
                + "/" + UUID.randomUUID();
        List<String> keys = new ArrayList<>();
        for (MultipartFile archivo : archivos) {
            byte[] contenido = leerArchivo(archivo);
            String key = carpeta + "/" + nombreSeguro(archivo.getOriginalFilename());
            storageService.subir(key, contenido, contentTypeDe(archivo));
            keys.add(key);
        }

        Siniestro siniestro = new Siniestro();
        siniestro.setSuscripcionId(suscripcion.getIdSuscripcion());
        siniestro.setPacienteRunP(run);
        siniestro.setTipo(tipoNormalizado);
        siniestro.setDescripcion(descripcion.trim());
        siniestro.setEstado("INGRESADO");
        siniestro.setImagenes(keys);
        siniestro.setMontoEstimadoClp(montoEstimadoClp);
        siniestro.setMontoEstimadoUsd(montoEstimadoUsd);
        siniestro.setDeducibleClp(cobertura.getDeducibleClp());
        siniestro.setDeducibleUsd(cobertura.getDeducibleUsd());
        siniestro = siniestroRepository.save(siniestro);

        return aRespuesta(siniestro, false);
    }

    public List<SiniestroResponse> listarMios(AuthUser usuario, String pacienteRunP) {
        String run = resolverPacienteRun(usuario, pacienteRunP);
        return siniestroRepository.findByPacienteRunPOrderByCreadoEnDesc(run)
                .stream()
                .map(siniestro -> aRespuesta(siniestro, false))
                .toList();
    }

    public List<SiniestroResponse> listarAdmin() {
        return siniestroRepository.findAllByOrderByCreadoEnDesc()
                .stream()
                .map(siniestro -> aRespuesta(siniestro, true))
                .toList();
    }

    @Transactional
    public SiniestroResponse actualizarAdmin(AuthUser usuario, Integer id,
            ActualizarSiniestroRequest request) {
        if (request == null || estaVacio(request.estado())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Debes indicar el estado (APROBADO o RECHAZADO).");
        }
        String estado = request.estado().trim().toUpperCase(Locale.ROOT);
        if (!"APROBADO".equals(estado) && !"RECHAZADO".equals(estado)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Estado invalido. Usa APROBADO o RECHAZADO.");
        }
        Siniestro siniestro = siniestroRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Siniestro no encontrado."));
        if (siniestro.getResueltoEn() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Este siniestro ya fue resuelto.");
        }
        siniestro.setEstado(estado);
        siniestro.setObservaciones(request.observaciones());
        siniestro.setResueltoPor(resueltoPor(usuario));
        siniestro.setResueltoEn(LocalDateTime.now());
        siniestroRepository.save(siniestro);
        return aRespuesta(siniestro, true);
    }

    private String normalizarTipo(String tipo) {
        String valor = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!TIPOS.contains(valor)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Tipo invalido. Usa MANTENCION, RUPTURA o PERDIDA.");
        }
        return valor;
    }

    private List<MultipartFile> archivosValidos(List<MultipartFile> fotos) {
        List<MultipartFile> validos = new ArrayList<>();
        if (fotos == null) {
            return validos;
        }
        for (MultipartFile archivo : fotos) {
            if (archivo == null || archivo.isEmpty()) {
                continue;
            }
            if (archivo.getSize() > MAX_BYTES_POR_FOTO) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Cada foto puede pesar hasta 10 MB.");
            }
            if (!esImagen(archivo)) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Solo se permiten imagenes (JPG, PNG, WEBP o GIF).");
            }
            validos.add(archivo);
        }
        return validos;
    }

    private boolean esImagen(MultipartFile archivo) {
        String contentType = archivo.getContentType();
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return true;
        }
        String nombre = archivo.getOriginalFilename() == null
                ? ""
                : archivo.getOriginalFilename().toLowerCase(Locale.ROOT);
        return nombre.endsWith(".jpg") || nombre.endsWith(".jpeg")
                || nombre.endsWith(".png") || nombre.endsWith(".webp") || nombre.endsWith(".gif");
    }

    private byte[] leerArchivo(MultipartFile archivo) {
        try {
            return archivo.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No se pudo leer una de las fotos.");
        }
    }

    private String contentTypeDe(MultipartFile archivo) {
        String contentType = archivo.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            return contentType;
        }
        String nombre = archivo.getOriginalFilename() == null
                ? ""
                : archivo.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (nombre.endsWith(".png")) return "image/png";
        if (nombre.endsWith(".webp")) return "image/webp";
        if (nombre.endsWith(".gif")) return "image/gif";
        return "image/jpeg";
    }

    private String nombreSeguro(String original) {
        if (estaVacio(original)) {
            return "foto.jpg";
        }
        String base = original.replace('\\', '/');
        int corte = base.lastIndexOf('/');
        if (corte >= 0) {
            base = base.substring(corte + 1);
        }
        String limpio = base.replaceAll("[^A-Za-z0-9._-]+", "_");
        if (limpio.length() > 80) {
            limpio = limpio.substring(limpio.length() - 80);
        }
        return limpio.isBlank() ? "foto.jpg" : limpio;
    }

    private SiniestroResponse aRespuesta(Siniestro siniestro, boolean conUrls) {
        List<String> imagenes = siniestro.getImagenes() == null ? List.of() : siniestro.getImagenes();
        List<String> urls = conUrls
                ? imagenes.stream().map(storageService::presign).filter(u -> u != null).toList()
                : List.of();
        return new SiniestroResponse(
                siniestro.getIdSiniestro(),
                siniestro.getSuscripcionId(),
                siniestro.getPacienteRunP(),
                siniestro.getTipo(),
                siniestro.getDescripcion(),
                siniestro.getEstado(),
                imagenes,
                urls,
                siniestro.getMontoEstimadoClp(),
                siniestro.getMontoEstimadoUsd(),
                siniestro.getDeducibleClp(),
                siniestro.getDeducibleUsd(),
                siniestro.getObservaciones(),
                siniestro.getResueltoPor(),
                siniestro.getCreadoEn(),
                siniestro.getResueltoEn());
    }

    private String resueltoPor(AuthUser usuario) {
        if (usuario == null) {
            return "admin";
        }
        if (!estaVacio(usuario.subject())) {
            return usuario.subject().trim();
        }
        return usuario.nombre() != null && !usuario.nombre().isBlank()
                ? usuario.nombre().trim()
                : "admin";
    }

    private String resolverPacienteRun(AuthUser usuario, String pacienteRunP) {
        String rol = rol(usuario);
        if (usuario == null || estaVacio(usuario.run())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Sesion sin paciente asociado.");
        }
        if ("PACIENTE".equals(rol)) {
            if (!estaVacio(pacienteRunP) && !pacienteRunP.trim().equalsIgnoreCase(usuario.run())) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "No puedes operar sobre otro paciente.");
            }
            return usuario.run().trim();
        }
        if ("FAMILIAR".equals(rol)) {
            if (estaVacio(pacienteRunP)) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Debes indicar el paciente al que representas.");
            }
            List<FamiliarPaciente> vinculos = familiarPacienteRepository
                    .findByFamiliaresRun(usuario.run());
            for (FamiliarPaciente vinculo : vinculos) {
                if (vinculo.getPacientesRunP() != null
                        && vinculo.getPacientesRunP().equalsIgnoreCase(pacienteRunP.trim())) {
                    return vinculo.getPacientesRunP();
                }
            }
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "No tienes acceso a ese paciente.");
        }
        throw new ApiException(HttpStatus.FORBIDDEN,
                "Solo pacientes o familiares pueden declarar siniestros.");
    }

    private String rol(AuthUser usuario) {
        return usuario != null && usuario.rol() != null
                ? usuario.rol().trim().toUpperCase(Locale.ROOT)
                : "";
    }

    private boolean estaVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
