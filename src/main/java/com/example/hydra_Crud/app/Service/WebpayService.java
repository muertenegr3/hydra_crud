package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.FinalizarInscripcionWebpayRequest;
import com.example.hydra_Crud.app.Dto.IniciarInscripcionWebpayRequest;
import com.example.hydra_Crud.app.Dto.IniciarInscripcionWebpayResponse;
import com.example.hydra_Crud.app.Dto.SuscripcionResponse;
import com.example.hydra_Crud.app.Dto.WebpayCobroResponse;
import com.example.hydra_Crud.app.Entity.CobroRecurrente;
import com.example.hydra_Crud.app.Entity.EstadoPago;
import com.example.hydra_Crud.app.Entity.FamiliarPaciente;
import com.example.hydra_Crud.app.Entity.MetodoPago;
import com.example.hydra_Crud.app.Entity.Pago;
import com.example.hydra_Crud.app.Entity.Plan;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Exception.ApiException;
import com.example.hydra_Crud.app.Exception.PayPalApiException;
import com.example.hydra_Crud.app.Exception.WebpayApiException;
import com.example.hydra_Crud.app.Repository.CobroRecurrenteRepository;
import com.example.hydra_Crud.app.Repository.EstadoPagoRepository;
import com.example.hydra_Crud.app.Repository.FamiliarPacienteRepository;
import com.example.hydra_Crud.app.Repository.MetodoPagoRepository;
import com.example.hydra_Crud.app.Repository.PagoRepository;
import com.example.hydra_Crud.app.Repository.PlanRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import com.example.hydra_Crud.app.Utils.HashUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
public class WebpayService {

    private static final Logger log = LoggerFactory.getLogger(WebpayService.class);
    private static final DateTimeFormatter FORMATO_FECHA_BUY_ORDER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final WebpayClient webpayClient;
    private final PayPalClient paypalClient;
    private final PlanRepository planRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    private final CobroRecurrenteRepository cobroRecurrenteRepository;
    private final MetodoPagoRepository metodoPagoRepository;
    private final EstadoPagoRepository estadoPagoRepository;
    private final FamiliarPacienteRepository familiarPacienteRepository;
    private final PagoNotificacionService pagoNotificacionService;
    private final String webBaseUrl;

    public WebpayService(
            WebpayClient webpayClient,
            PayPalClient paypalClient,
            PlanRepository planRepository,
            SuscripcionRepository suscripcionRepository,
            PagoRepository pagoRepository,
            CobroRecurrenteRepository cobroRecurrenteRepository,
            MetodoPagoRepository metodoPagoRepository,
            EstadoPagoRepository estadoPagoRepository,
            FamiliarPacienteRepository familiarPacienteRepository,
            PagoNotificacionService pagoNotificacionService,
            @Value("${app.web-base-url}") String webBaseUrl) {
        this.webpayClient = webpayClient;
        this.paypalClient = paypalClient;
        this.planRepository = planRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.pagoRepository = pagoRepository;
        this.cobroRecurrenteRepository = cobroRecurrenteRepository;
        this.metodoPagoRepository = metodoPagoRepository;
        this.estadoPagoRepository = estadoPagoRepository;
        this.familiarPacienteRepository = familiarPacienteRepository;
        this.pagoNotificacionService = pagoNotificacionService;
        this.webBaseUrl = webBaseUrl;
    }

    private record CobroResultado(Pago pago, boolean aprobado, String mensaje) {
    }

    public IniciarInscripcionWebpayResponse iniciarInscripcion(AuthUser usuario,
            IniciarInscripcionWebpayRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Datos de inscripcion incompletos.");
        }
        if (!webpayClient.habilitado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Webpay no esta configurado en el servidor.");
        }
        String email = request.email() == null ? "" : request.email().trim();
        if (estaVacio(email) || !email.contains("@")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Debes indicar un correo valido para inscribir la tarjeta.");
        }

        String run = resolverPacienteRun(usuario, request.pacienteRunP());
        Plan plan = planActivo(request.idPlan());
        String ciclo = normalizarCiclo(request.ciclo());
        prepararPendiente(run);

        Suscripcion suscripcion = new Suscripcion();
        suscripcion.setPacienteRunP(run);
        if ("FAMILIAR".equals(rol(usuario))) {
            suscripcion.setFamiliarRun(usuario.run());
        }
        suscripcion.setPlanIdPlan(plan.getIdPlan());
        suscripcion.setCiclo(ciclo);
        suscripcion.setGateway("WEBPAY");
        suscripcion.setMoneda("CLP");
        suscripcion.setEstado("PENDIENTE");
        suscripcion.setInscripcionEstado("PENDIENTE");
        suscripcion.setTbkUsername(usernamePara(run));
        suscripcion.setIntentosFallidos(0);
        suscripcion = suscripcionRepository.saveAndFlush(suscripcion);

        String responseUrl = baseWeb() + "/pago/webpay/inscripcion?id=" + suscripcion.getIdSuscripcion();
        try {
            JsonNode respuesta = webpayClient.iniciarInscripcion(
                    suscripcion.getTbkUsername(), email, responseUrl);
            String token = respuesta != null ? respuesta.path("token").asText(null) : null;
            String urlWebpay = respuesta != null ? respuesta.path("url_webpay").asText(null) : null;
            if (estaVacio(token) || estaVacio(urlWebpay)) {
                throw new WebpayApiException("Webpay no devolvio token o URL de inscripcion");
            }
            return new IniciarInscripcionWebpayResponse(suscripcion.getIdSuscripcion(), token, urlWebpay);
        } catch (RuntimeException e) {
            suscripcionRepository.delete(suscripcion);
            throw e;
        }
    }

    public WebpayCobroResponse finalizarInscripcion(AuthUser usuario,
            FinalizarInscripcionWebpayRequest request) {
        if (request == null || estaVacio(request.token())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Token de inscripcion invalido.");
        }
        if (!webpayClient.habilitado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Webpay no esta configurado en el servidor.");
        }
        Suscripcion suscripcion = cargarPropia(usuario, request.idSuscripcion(), request.pacienteRunP());
        if (!"WEBPAY".equals(suscripcion.getGateway())) {
            throw new ApiException(HttpStatus.CONFLICT, "La suscripcion no es de Webpay.");
        }
        if (!estaVacio(suscripcion.getTbkUser()) && "ACTIVA".equals(suscripcion.getInscripcionEstado())) {
            return respuesta(suscripcion, null, null, "La inscripcion ya estaba finalizada.");
        }

        JsonNode fin = webpayClient.finalizarInscripcion(request.token().trim());
        int responseCode = fin != null ? fin.path("response_code").asInt(-999) : -999;
        String tbkUser = fin != null ? fin.path("tbk_user").asText(null) : null;
        if (responseCode != 0 || estaVacio(tbkUser)) {
            suscripcion.setInscripcionEstado("RECHAZADA");
            suscripcion.setEstado("CANCELADA");
            suscripcionRepository.save(suscripcion);
            return respuesta(suscripcion, null, responseCode,
                    "La inscripcion fue rechazada o expiro en Transbank.");
        }

        suscripcion.setTbkUser(tbkUser);
        suscripcion.setTarjetaTipo(recortar(fin.path("card_type").asText(null), 15));
        suscripcion.setTarjetaUltimos4(ultimos4(fin.path("card_number").asText(null)));
        suscripcion.setInscripcionEstado("ACTIVA");
        suscripcionRepository.saveAndFlush(suscripcion);

        try {
            CobroResultado resultado = cobrarPeriodo(suscripcion);
            return respuesta(suscripcion, resultado.pago(), null, resultado.mensaje());
        } catch (WebpayApiException e) {
            log.warn("Webpay: no se pudo confirmar el primer cobro de la suscripcion {}: {}",
                    suscripcion.getIdSuscripcion(), e.getMessage());
            return respuesta(suscripcion, null, null,
                    "Inscripcion guardada; no se pudo confirmar el primer cobro.");
        }
    }

    public WebpayCobroResponse cobrarAhora(AuthUser usuario, Integer idSuscripcion) {
        if (!webpayClient.habilitado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Webpay no esta configurado en el servidor.");
        }
        Suscripcion suscripcion = cargarPropia(usuario, idSuscripcion, null);
        validarListaParaCobrar(suscripcion);
        CobroResultado resultado = cobrarPeriodo(suscripcion);
        return respuesta(suscripcion, resultado.pago(), null, resultado.mensaje());
    }

    public void cobrarPeriodoProgramado(Suscripcion suscripcion) {
        if (suscripcion == null) {
            return;
        }
        if (!webpayClient.habilitado()) {
            log.warn("Webpay no configurado; se omite el cobro programado de la suscripcion {}",
                    suscripcion.getIdSuscripcion());
            return;
        }
        CobroResultado resultado;
        try {
            resultado = cobrarPeriodo(suscripcion);
        } catch (WebpayApiException e) {
            log.warn("Webpay: error en el cobro programado de la suscripcion {}: {}",
                    suscripcion.getIdSuscripcion(), e.getMessage());
            return;
        }
        if (!resultado.aprobado()) {
            int intentos = suscripcion.getIntentosFallidos() == null ? 0 : suscripcion.getIntentosFallidos();
            if (intentos < 3) {
                suscripcion.setEstado("ACTIVA");
                suscripcionRepository.save(suscripcion);
            }
        }
        notificarResultado(suscripcion, resultado.aprobado());
    }

    public SuscripcionResponse cobrarAdministrativo(Integer idSuscripcion) {
        if (!webpayClient.habilitado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Webpay no esta configurado en el servidor.");
        }
        Suscripcion suscripcion = cargarSuscripcion(idSuscripcion);
        validarListaParaCobrar(suscripcion);
        CobroResultado resultado = cobrarPeriodo(suscripcion);
        notificarResultado(suscripcion, resultado.aprobado());
        return aSuscripcionResponse(suscripcion);
    }

    private void notificarResultado(Suscripcion suscripcion, boolean aprobado) {
        if (aprobado) {
            pagoNotificacionService.cobroAprobado(suscripcion);
            return;
        }
        int intentos = suscripcion.getIntentosFallidos() == null ? 0 : suscripcion.getIntentosFallidos();
        if (intentos >= 3) {
            pagoNotificacionService.suspendida(suscripcion);
        } else {
            pagoNotificacionService.cobroFallido(suscripcion);
        }
    }

    public SuscripcionResponse obtenerSuscripcionResponse(AuthUser usuario, Integer idSuscripcion) {
        Suscripcion suscripcion = cargarPropia(usuario, idSuscripcion, null);
        return aSuscripcionResponse(suscripcion);
    }

    public SuscripcionResponse cancelarSuscripcion(AuthUser usuario, Integer idSuscripcion) {
        Suscripcion suscripcion = cargarPropia(usuario, idSuscripcion, null);
        if (!"WEBPAY".equals(suscripcion.getGateway())) {
            throw new ApiException(HttpStatus.CONFLICT, "La suscripcion no es de Webpay.");
        }
        if ("CANCELADA".equals(suscripcion.getEstado())) {
            return aSuscripcionResponse(suscripcion);
        }
        boolean pendiente = "PENDIENTE".equals(suscripcion.getEstado());
        if (!estaVacio(suscripcion.getTbkUser()) && !estaVacio(suscripcion.getTbkUsername())) {
            try {
                webpayClient.removerInscripcion(suscripcion.getTbkUsername(), suscripcion.getTbkUser());
            } catch (WebpayApiException e) {
                if (!pendiente) {
                    throw e;
                }
                log.warn("No se pudo eliminar la inscripcion Webpay pendiente {}: {}",
                        suscripcion.getIdSuscripcion(), e.getMessage());
            }
        }
        suscripcion.setEstado("CANCELADA");
        suscripcion.setInscripcionEstado(
                !estaVacio(suscripcion.getTbkUser()) ? "ELIMINADA" : "CANCELADA");
        suscripcion.setFechaCancelacion(LocalDateTime.now());
        suscripcion.setProximoCobro(null);
        suscripcionRepository.save(suscripcion);
        return aSuscripcionResponse(suscripcion);
    }

    private void validarListaParaCobrar(Suscripcion suscripcion) {
        if (!"WEBPAY".equals(suscripcion.getGateway())) {
            throw new ApiException(HttpStatus.CONFLICT, "La suscripcion no es de Webpay.");
        }
        if (!"ACTIVA".equals(suscripcion.getInscripcionEstado()) || estaVacio(suscripcion.getTbkUser())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "La tarjeta aun no esta inscrita en Webpay.");
        }
        if ("CANCELADA".equals(suscripcion.getEstado())) {
            throw new ApiException(HttpStatus.CONFLICT, "La suscripcion esta cancelada.");
        }
    }

    private CobroResultado cobrarPeriodo(Suscripcion suscripcion) {
        Plan plan = planRepository.findById(suscripcion.getPlanIdPlan())
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Plan no encontrado."));
        Integer monto = "ANUAL".equals(suscripcion.getCiclo())
                ? plan.getPrecioClpAnual()
                : plan.getPrecioClpMensual();
        if (monto == null || monto <= 0) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "El plan no tiene precio CLP configurado.");
        }

        int intento = cobroRecurrenteRepository
                .findBySuscripcionIdOrderByFechaIntentoDesc(suscripcion.getIdSuscripcion()).size() + 1;
        String childBuyOrder = buyOrder(suscripcion.getIdSuscripcion(), intento);
        String parentBuyOrder = childBuyOrder + "P";

        JsonNode respuesta;
        try {
            respuesta = webpayClient.cobrar(suscripcion.getTbkUsername(), suscripcion.getTbkUser(),
                    parentBuyOrder, childBuyOrder, monto);
        } catch (WebpayApiException e) {
            int intentos = suscripcion.getIntentosFallidos() == null ? 0 : suscripcion.getIntentosFallidos();
            suscripcion.setIntentosFallidos(intentos + 1);
            suscripcionRepository.save(suscripcion);
            throw e;
        }

        JsonNode detalle = respuesta != null ? respuesta.path("details").path(0) : null;
        JsonNode efectivo = detalle != null && !detalle.isMissingNode() ? detalle : respuesta;
        int responseCode = efectivo != null ? efectivo.path("response_code").asInt(-999) : -999;
        String authorizationCode = efectivo != null
                ? recortar(efectivo.path("authorization_code").asText(null), 50)
                : null;
        boolean aprobado = responseCode == 0;

        Pago pago = registrarPagoWebpay(suscripcion, monto, childBuyOrder, parentBuyOrder,
                authorizationCode, responseCode, aprobado);

        CobroRecurrente cobro = new CobroRecurrente();
        cobro.setSuscripcionId(suscripcion.getIdSuscripcion());
        cobro.setFechaIntento(LocalDateTime.now());
        cobro.setMontoClp(monto);
        cobro.setBuyOrder(childBuyOrder);
        cobro.setIntento(intento);
        cobro.setEstado(aprobado ? "APROBADO" : "RECHAZADO");
        cobro.setResponseCode(responseCode);
        cobro.setAuthorizationCode(authorizationCode);
        cobro.setMensaje(aprobado ? "Cobro aprobado." : "Cobro rechazado por Transbank.");
        cobroRecurrenteRepository.save(cobro);

        if (aprobado) {
            suscripcion.setEstado("ACTIVA");
            if (suscripcion.getFechaInicio() == null) {
                suscripcion.setFechaInicio(LocalDateTime.now());
            }
            suscripcion.setProximoCobro(sumarCiclo(LocalDate.now(), suscripcion.getCiclo()));
            suscripcion.setIntentosFallidos(0);
        } else {
            int intentos = (suscripcion.getIntentosFallidos() == null ? 0 : suscripcion.getIntentosFallidos()) + 1;
            suscripcion.setIntentosFallidos(intentos);
            if (intentos >= 3) {
                suscripcion.setEstado("SUSPENDIDA");
                suscripcion.setProximoCobro(null);
            } else {
                suscripcion.setEstado("PENDIENTE");
                suscripcion.setProximoCobro(LocalDate.now().plusDays(intentos == 1 ? 2 : 3));
            }
        }
        suscripcionRepository.save(suscripcion);

        return new CobroResultado(pago, aprobado,
                aprobado ? "Inscripcion y primer cobro aprobados." : "Cobro rechazado por Transbank.");
    }

    private Pago registrarPagoWebpay(Suscripcion suscripcion, Integer monto, String childBuyOrder,
            String parentBuyOrder, String authorizationCode, int responseCode, boolean aprobado) {
        Pago pago = new Pago();
        pago.setMonto(BigDecimal.valueOf(monto));
        pago.setFecha(LocalDate.now());
        pago.setPacienteRunP(suscripcion.getPacienteRunP());
        pago.setMetodoPagoIdMetodo(idMetodo("WEBPAY"));
        pago.setEstadoPagoIdEstado(idEstado(aprobado ? "APROBADO" : "RECHAZADO"));
        pago.setMoneda("CLP");
        pago.setGateway("WEBPAY");
        pago.setTipo("SUSCRIPCION");
        pago.setSuscripcionIdSuscripcion(suscripcion.getIdSuscripcion());
        pago.setTbkBuyOrder(childBuyOrder);
        pago.setTbkAuthorizationCode(authorizationCode);
        pago.setTbkResponseCode(responseCode);
        pago.setReferencia("parent:" + parentBuyOrder);
        return pagoRepository.save(pago);
    }

    private void prepararPendiente(String run) {
        List<Suscripcion> existentes = suscripcionRepository
                .findByPacienteRunPOrderByCreadoEnDesc(run);
        for (Suscripcion existente : existentes) {
            String estado = existente.getEstado();
            if ("ACTIVA".equals(estado) || "SUSPENDIDA".equals(estado)) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Ya tienes un plan en curso. Administra tu plan desde tu perfil.");
            }
            if ("PENDIENTE".equals(estado)) {
                limpiarPendiente(existente);
                suscripcionRepository.delete(existente);
            }
        }
    }

    private void limpiarPendiente(Suscripcion existente) {
        if ("WEBPAY".equals(existente.getGateway())
                && !estaVacio(existente.getTbkUser()) && !estaVacio(existente.getTbkUsername())) {
            try {
                webpayClient.removerInscripcion(existente.getTbkUsername(), existente.getTbkUser());
            } catch (WebpayApiException e) {
                log.warn("No se pudo eliminar la inscripcion Webpay pendiente {}: {}",
                        existente.getIdSuscripcion(), e.getMessage());
            }
        }
        if ("PAYPAL".equals(existente.getGateway())
                && !estaVacio(existente.getPaypalSubscriptionId())) {
            try {
                paypalClient.cancelarSuscripcion(existente.getPaypalSubscriptionId(),
                        "Reemplazada por una nueva suscripcion");
            } catch (PayPalApiException e) {
                log.warn("No se pudo cancelar la suscripcion PayPal pendiente {}: {}",
                        existente.getIdSuscripcion(), e.getMessage());
            }
        }
    }

    private Suscripcion cargarPropia(AuthUser usuario, Integer idSuscripcion, String pacienteRunP) {
        resolverPacienteRun(usuario, pacienteRunP);
        Suscripcion suscripcion = cargarSuscripcion(idSuscripcion);
        validarPropiedad(usuario, suscripcion);
        return suscripcion;
    }

    private Suscripcion cargarSuscripcion(Integer idSuscripcion) {
        if (idSuscripcion == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Suscripcion invalida.");
        }
        return suscripcionRepository.findById(idSuscripcion)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Suscripcion no encontrada."));
    }

    private SuscripcionResponse aSuscripcionResponse(Suscripcion suscripcion) {
        Plan plan = suscripcion.getPlanIdPlan() != null
                ? planRepository.findById(suscripcion.getPlanIdPlan()).orElse(null)
                : null;
        return new SuscripcionResponse(
                suscripcion.getIdSuscripcion(),
                plan != null ? plan.getCodigo() : null,
                plan != null ? plan.getNombre() : null,
                suscripcion.getCiclo(),
                suscripcion.getGateway(),
                suscripcion.getMoneda(),
                suscripcion.getEstado(),
                suscripcion.getTarjetaTipo(),
                suscripcion.getTarjetaUltimos4(),
                suscripcion.getPaypalSubscriptionId(),
                suscripcion.getFechaInicio(),
                suscripcion.getProximoCobro(),
                suscripcion.getFechaCancelacion());
    }

    private WebpayCobroResponse respuesta(Suscripcion suscripcion, Pago pago,
            Integer responseCode, String mensaje) {
        Integer codigo = responseCode != null
                ? responseCode
                : (pago != null ? pago.getTbkResponseCode() : null);
        return new WebpayCobroResponse(
                suscripcion.getIdSuscripcion(),
                suscripcion.getEstado(),
                suscripcion.getInscripcionEstado(),
                suscripcion.getTarjetaTipo(),
                suscripcion.getTarjetaUltimos4(),
                suscripcion.getProximoCobro(),
                pago != null ? pago.getIdPago() : null,
                codigo,
                mensaje);
    }

    private String usernamePara(String run) {
        return "hydra_" + HashUtils.HASHEO(run).substring(0, 32);
    }

    private String buyOrder(Integer idSuscripcion, int intento) {
        return "H" + String.format(Locale.ROOT, "%08d", idSuscripcion)
                + LocalDate.now().format(FORMATO_FECHA_BUY_ORDER)
                + String.format(Locale.ROOT, "%02d", intento);
    }

    private LocalDate sumarCiclo(LocalDate base, String ciclo) {
        return "ANUAL".equals(ciclo) ? base.plusYears(1) : base.plusMonths(1);
    }

    private String ultimos4(String cardNumber) {
        if (estaVacio(cardNumber)) {
            return null;
        }
        String limpio = cardNumber.replaceAll("\\D+", "");
        if (limpio.isEmpty()) {
            return null;
        }
        return limpio.length() > 4 ? limpio.substring(limpio.length() - 4) : limpio;
    }

    private String recortar(String valor, int max) {
        if (estaVacio(valor)) {
            return null;
        }
        String limpio = valor.trim();
        return limpio.length() > max ? limpio.substring(0, max) : limpio;
    }

    private Integer idMetodo(String descripcion) {
        MetodoPago metodo = metodoPagoRepository.findByDescripcionIgnoreCase(descripcion)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Falta configurar el metodo de pago " + descripcion + "."));
        return metodo.getIdMetodo();
    }

    private Integer idEstado(String descripcion) {
        EstadoPago estado = estadoPagoRepository.findByDescripcionIgnoreCase(descripcion)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Falta configurar el estado de pago " + descripcion + "."));
        return estado.getIdEstado();
    }

    private Plan planActivo(Integer idPlan) {
        if (idPlan == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Debes indicar un plan.");
        }
        Plan plan = planRepository.findById(idPlan)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Plan no encontrado."));
        if (!Boolean.TRUE.equals(plan.getActivo())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El plan no esta disponible.");
        }
        return plan;
    }

    private String normalizarCiclo(String ciclo) {
        String valor = ciclo == null ? "" : ciclo.trim().toUpperCase();
        return switch (valor) {
            case "ANUAL", "ANNUAL", "YEAR" -> "ANUAL";
            case "MENSUAL", "MONTHLY", "MONTH", "" -> "MENSUAL";
            default -> throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Ciclo invalido. Usa MENSUAL o ANUAL.");
        };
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
                "Solo pacientes o familiares pueden contratar planes.");
    }

    private void validarPropiedad(AuthUser usuario, Suscripcion suscripcion) {
        String rol = rol(usuario);
        if ("PACIENTE".equals(rol)) {
            if (suscripcion.getPacienteRunP() == null
                    || usuario.run() == null
                    || !suscripcion.getPacienteRunP().equalsIgnoreCase(usuario.run())) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "No puedes acceder a esta suscripcion.");
            }
            return;
        }
        if ("FAMILIAR".equals(rol)) {
            if (suscripcion.getFamiliarRun() != null
                    && usuario.run() != null
                    && suscripcion.getFamiliarRun().equalsIgnoreCase(usuario.run())) {
                return;
            }
            if (!estaVacio(usuario.run()) && !estaVacio(suscripcion.getPacienteRunP())) {
                for (FamiliarPaciente vinculo : familiarPacienteRepository
                        .findByFamiliaresRun(usuario.run())) {
                    if (vinculo.getPacientesRunP() != null
                            && vinculo.getPacientesRunP()
                                    .equalsIgnoreCase(suscripcion.getPacienteRunP())) {
                        return;
                    }
                }
            }
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "No puedes acceder a esta suscripcion.");
        }
        throw new ApiException(HttpStatus.FORBIDDEN,
                "Solo el paciente o un familiar pueden gestionar suscripciones.");
    }

    private String baseWeb() {
        if (estaVacio(webBaseUrl)) {
            return "";
        }
        return webBaseUrl.endsWith("/")
                ? webBaseUrl.substring(0, webBaseUrl.length() - 1)
                : webBaseUrl;
    }

    private String rol(AuthUser usuario) {
        return usuario != null && usuario.rol() != null
                ? usuario.rol().trim().toUpperCase()
                : "";
    }

    private boolean estaVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
