package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.CrearOrdenRequest;
import com.example.hydra_Crud.app.Dto.CrearOrdenResponse;
import com.example.hydra_Crud.app.Dto.IniciarSuscripcionResponse;
import com.example.hydra_Crud.app.Dto.PagoResponse;
import com.example.hydra_Crud.app.Dto.SuscripcionRequest;
import com.example.hydra_Crud.app.Dto.SuscripcionResponse;
import com.example.hydra_Crud.app.Entity.EstadoPago;
import com.example.hydra_Crud.app.Entity.EventoPaypal;
import com.example.hydra_Crud.app.Entity.FamiliarPaciente;
import com.example.hydra_Crud.app.Entity.MetodoPago;
import com.example.hydra_Crud.app.Entity.Pago;
import com.example.hydra_Crud.app.Entity.Plan;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Exception.ApiException;
import com.example.hydra_Crud.app.Exception.PayPalApiException;
import com.example.hydra_Crud.app.Repository.EstadoPagoRepository;
import com.example.hydra_Crud.app.Repository.EventoPaypalRepository;
import com.example.hydra_Crud.app.Repository.FamiliarPacienteRepository;
import com.example.hydra_Crud.app.Repository.MetodoPagoRepository;
import com.example.hydra_Crud.app.Repository.PagoRepository;
import com.example.hydra_Crud.app.Repository.PlanRepository;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import com.example.hydra_Crud.app.Utils.HashUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class PayPalService {

    private static final Logger log = LoggerFactory.getLogger(PayPalService.class);

    private final PayPalClient paypalClient;
    private final ObjectMapper objectMapper;
    private final PlanRepository planRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    private final MetodoPagoRepository metodoPagoRepository;
    private final EstadoPagoRepository estadoPagoRepository;
    private final FamiliarPacienteRepository familiarPacienteRepository;
    private final EventoPaypalRepository eventoPaypalRepository;
    private final String webBaseUrl;

    public PayPalService(
            PayPalClient paypalClient,
            ObjectMapper objectMapper,
            PlanRepository planRepository,
            SuscripcionRepository suscripcionRepository,
            PagoRepository pagoRepository,
            MetodoPagoRepository metodoPagoRepository,
            EstadoPagoRepository estadoPagoRepository,
            FamiliarPacienteRepository familiarPacienteRepository,
            EventoPaypalRepository eventoPaypalRepository,
            @Value("${app.web-base-url}") String webBaseUrl) {
        this.paypalClient = paypalClient;
        this.objectMapper = objectMapper;
        this.planRepository = planRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.pagoRepository = pagoRepository;
        this.metodoPagoRepository = metodoPagoRepository;
        this.estadoPagoRepository = estadoPagoRepository;
        this.familiarPacienteRepository = familiarPacienteRepository;
        this.eventoPaypalRepository = eventoPaypalRepository;
        this.webBaseUrl = webBaseUrl;
    }

    // ─────────────── Catalogo PayPal ───────────────

    public Map<String, Object> sincronizarPlanes() {
        if (!paypalClient.habilitado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "PayPal no esta configurado en el servidor.");
        }

        List<Map<String, Object>> resultado = new ArrayList<>();
        for (Plan plan : planRepository.findByActivoTrueOrderByOrdenAsc()) {
            if (estaVacio(plan.getPaypalProductId())) {
                JsonNode producto = paypalClient.crearProducto(
                        "Hydra " + plan.getNombre(),
                        plan.getDescripcion() != null ? plan.getDescripcion() : plan.getNombre());
                String id = idDe(producto, "producto");
                plan.setPaypalProductId(id);
                planRepository.save(plan);
            }

            if (estaVacio(plan.getPaypalPlanMensualId())) {
                JsonNode mensual = paypalClient.crearPlanBilling(
                        plan.getPaypalProductId(),
                        "Hydra " + plan.getNombre() + " Mensual",
                        "Suscripcion mensual " + plan.getNombre(),
                        plan.getPrecioUsdMensual(), "MONTH");
                plan.setPaypalPlanMensualId(idDe(mensual, "plan mensual"));
                planRepository.save(plan);
            }

            if (estaVacio(plan.getPaypalPlanAnualId())) {
                JsonNode anual = paypalClient.crearPlanBilling(
                        plan.getPaypalProductId(),
                        "Hydra " + plan.getNombre() + " Anual",
                        "Suscripcion anual " + plan.getNombre(),
                        plan.getPrecioUsdAnual(), "YEAR");
                plan.setPaypalPlanAnualId(idDe(anual, "plan anual"));
                planRepository.save(plan);
            }

            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("idPlan", plan.getIdPlan());
            fila.put("codigo", plan.getCodigo());
            fila.put("paypalProductId", plan.getPaypalProductId());
            fila.put("paypalPlanMensualId", plan.getPaypalPlanMensualId());
            fila.put("paypalPlanAnualId", plan.getPaypalPlanAnualId());
            resultado.add(fila);
        }
        return Map.of("planes", resultado);
    }

    // ─────────────── Suscripciones ───────────────

    @Transactional
    public IniciarSuscripcionResponse iniciarSuscripcion(AuthUser usuario, SuscripcionRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Datos de suscripcion incompletos.");
        }
        if (!paypalClient.habilitado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "PayPal no esta disponible en este momento.");
        }
        String run = resolverPacienteRun(usuario, request.pacienteRunP());
        Plan plan = planActivo(request.idPlan());
        String ciclo = normalizarCiclo(request.ciclo());
        String paypalPlanId = "ANUAL".equals(ciclo)
                ? plan.getPaypalPlanAnualId()
                : plan.getPaypalPlanMensualId();
        if (estaVacio(paypalPlanId)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Este plan aun no esta disponible en PayPal. Intenta nuevamente mas tarde.");
        }

        prepararSuscripcionExistente(run);

        Suscripcion suscripcion = new Suscripcion();
        suscripcion.setPacienteRunP(run);
        if ("FAMILIAR".equals(rol(usuario))) {
            suscripcion.setFamiliarRun(usuario.run());
        }
        suscripcion.setPlanIdPlan(plan.getIdPlan());
        suscripcion.setCiclo(ciclo);
        suscripcion.setGateway("PAYPAL");
        suscripcion.setMoneda("USD");
        suscripcion.setEstado("PENDIENTE");
        suscripcion.setInscripcionEstado("PENDIENTE");
        suscripcion = suscripcionRepository.saveAndFlush(suscripcion);

        String customId = "hy:" + suscripcion.getIdSuscripcion() + ":"
                + HashUtils.HASHEO(run).substring(0, 24);
        String retorno = baseWeb() + "/pago/resultado?gateway=paypal&tipo=suscripcion&id="
                + suscripcion.getIdSuscripcion();
        String cancelacion = baseWeb() + "/planes?pago=cancelado";

        try {
            JsonNode respuesta = paypalClient.crearSuscripcion(paypalPlanId, customId, retorno, cancelacion);
            String paypalId = respuesta != null ? respuesta.path("id").asText(null) : null;
            if (estaVacio(paypalId)) {
                throw new PayPalApiException("PayPal no devolvio el id de la suscripcion");
            }
            String approval = paypalClient.approvalUrl(respuesta);
            if (estaVacio(approval)) {
                throw new PayPalApiException("PayPal no devolvio la URL de aprobacion");
            }
            suscripcion.setPaypalSubscriptionId(paypalId);
            suscripcionRepository.save(suscripcion);
            return new IniciarSuscripcionResponse(suscripcion.getIdSuscripcion(), paypalId, approval);
        } catch (RuntimeException e) {
            suscripcionRepository.delete(suscripcion);
            throw e;
        }
    }

    @Transactional
    public SuscripcionResponse sincronizarSuscripcion(AuthUser usuario, Integer id) {
        Suscripcion suscripcion = buscarSuscripcionPropia(usuario, id);
        if (estaVacio(suscripcion.getPaypalSubscriptionId())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "La suscripcion no tiene una referencia de PayPal.");
        }
        JsonNode respuesta = paypalClient.obtenerSuscripcion(suscripcion.getPaypalSubscriptionId());
        aplicarEstadoPayPal(suscripcion, respuesta);
        suscripcionRepository.save(suscripcion);
        return aRespuesta(suscripcion);
    }

    @Transactional
    public void sincronizarSuscripcionSistema(Integer idSuscripcion) {
        if (idSuscripcion == null) {
            return;
        }
        Suscripcion suscripcion = suscripcionRepository.findById(idSuscripcion).orElse(null);
        if (suscripcion == null || estaVacio(suscripcion.getPaypalSubscriptionId())) {
            return;
        }
        JsonNode respuesta = paypalClient.obtenerSuscripcion(suscripcion.getPaypalSubscriptionId());
        aplicarEstadoPayPal(suscripcion, respuesta);
        suscripcionRepository.save(suscripcion);
    }

    @Transactional
    public SuscripcionResponse cancelarSuscripcion(AuthUser usuario, Integer id) {
        Suscripcion suscripcion = buscarSuscripcionPropia(usuario, id);
        if ("CANCELADA".equals(suscripcion.getEstado())) {
            return aRespuesta(suscripcion);
        }
        boolean pendiente = "PENDIENTE".equals(suscripcion.getEstado());
        if ("PAYPAL".equals(suscripcion.getGateway())
                && !estaVacio(suscripcion.getPaypalSubscriptionId())) {
            try {
                paypalClient.cancelarSuscripcion(suscripcion.getPaypalSubscriptionId(),
                        "Cancelada por el paciente");
            } catch (PayPalApiException e) {
                if (!pendiente) {
                    throw e;
                }
                log.warn("No se pudo cancelar en PayPal la suscripcion pendiente {}: {}",
                        suscripcion.getPaypalSubscriptionId(), e.getMessage());
            }
        }
        suscripcion.setEstado("CANCELADA");
        suscripcion.setFechaCancelacion(LocalDateTime.now());
        suscripcion.setProximoCobro(null);
        suscripcionRepository.save(suscripcion);
        return aRespuesta(suscripcion);
    }

    public SuscripcionResponse obtenerMia(AuthUser usuario, String pacienteRunP) {
        String run = resolverPacienteRun(usuario, pacienteRunP);
        List<Suscripcion> suscripciones = suscripcionRepository
                .findByPacienteRunPOrderByCreadoEnDesc(run);
        if (suscripciones.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No tienes un plan contratado.");
        }
        Suscripcion elegida = suscripciones.stream()
                .filter(s -> !"CANCELADA".equals(s.getEstado()))
                .findFirst()
                .orElse(suscripciones.get(0));
        return aRespuesta(elegida);
    }

    // ─────────────── Pago puntual ───────────────

    public CrearOrdenResponse crearOrden(AuthUser usuario, CrearOrdenRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Datos del pago incompletos.");
        }
        if (!paypalClient.habilitado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "PayPal no esta disponible en este momento.");
        }
        String run = resolverPacienteRun(usuario, request.pacienteRunP());
        Plan plan = planActivo(request.idPlan());
        String ciclo = normalizarCiclo(request.ciclo());
        BigDecimal monto = "ANUAL".equals(ciclo)
                ? plan.getPrecioUsdAnual()
                : plan.getPrecioUsdMensual();

        String customId = "hyo:" + HashUtils.HASHEO(run).substring(0, 32)
                + ":" + plan.getIdPlan() + ":" + ciclo;
        String descripcion = "Hydra " + plan.getNombre() + " ("
                + ("ANUAL".equals(ciclo) ? "anual" : "mensual") + ")";

        JsonNode respuesta = paypalClient.crearOrden(customId, descripcion, monto,
                baseWeb() + "/pago/resultado?gateway=paypal&tipo=orden",
                baseWeb() + "/planes?pago=cancelado");

        String orderId = respuesta != null ? respuesta.path("id").asText(null) : null;
        if (estaVacio(orderId)) {
            throw new PayPalApiException("PayPal no devolvio el id de la orden");
        }
        String approval = paypalClient.approvalUrl(respuesta);
        if (estaVacio(approval)) {
            throw new PayPalApiException("PayPal no devolvio la URL de aprobacion");
        }
        return new CrearOrdenResponse(orderId, approval, "USD", monto);
    }

    @Transactional
    public PagoResponse capturarOrden(AuthUser usuario, String orderId, String pacienteRunP) {
        if (estaVacio(orderId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Orden de PayPal invalida.");
        }
        String run = resolverPacienteRun(usuario, pacienteRunP);

        Optional<Pago> yaRegistrado = pagoRepository.findFirstByPaypalOrderId(orderId);
        if (yaRegistrado.isPresent()) {
            if (!yaRegistrado.get().getPacienteRunP().equalsIgnoreCase(run)) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "La orden no pertenece al paciente.");
            }
            return aRespuestaPago(yaRegistrado.get());
        }

        JsonNode orden = paypalClient.obtenerOrden(orderId);
        String customId = orden.path("purchase_units").path(0).path("custom_id").asText("");
        String esperado = "hyo:" + HashUtils.HASHEO(run).substring(0, 32) + ":";
        if (!customId.startsWith(esperado)) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "La orden no pertenece al paciente.");
        }

        String estado = orden.path("status").asText("");
        if ("COMPLETED".equals(estado)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "La orden ya fue capturada. Si el pago no aparece, contacta a soporte.");
        }
        if (!"APPROVED".equals(estado)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "La orden aun no esta aprobada en PayPal.");
        }

        JsonNode respuesta = paypalClient.capturarOrden(orderId);
        if (!"COMPLETED".equalsIgnoreCase(respuesta.path("status").asText())) {
            throw new PayPalApiException("PayPal no completo la orden");
        }

        JsonNode captura = respuesta.path("purchase_units").path(0)
                .path("payments").path("captures").path(0);
        String captureId = captura.path("id").asText(null);
        BigDecimal monto = new BigDecimal(captura.path("amount").path("value").asText("0"));
        String moneda = captura.path("amount").path("currency_code").asText("USD");

        String glosa = "Pago unico Hydra";
        String[] partes = customId.split(":");
        if (partes.length >= 4) {
            try {
                Plan plan = planRepository.findById(Integer.valueOf(partes[2])).orElse(null);
                if (plan != null) {
                    glosa = "Pago unico " + plan.getNombre() + " (" + partes[3].toLowerCase() + ")";
                }
            } catch (NumberFormatException ignored) {
                // glosa por defecto
            }
        }

        Pago pago = registrarPago(run, monto, moneda, "PAYPAL", "UNICO", null,
                orderId, captureId, glosa);
        return aRespuestaPago(pago);
    }

    public List<PagoResponse> listarPagosMios(AuthUser usuario, String pacienteRunP) {
        String run = resolverPacienteRun(usuario, pacienteRunP);
        return pagoRepository.findByPacienteRunPOrderByCreadoEnDesc(run)
                .stream()
                .map(this::aRespuestaPago)
                .toList();
    }

    // ─────────────── Webhooks ───────────────

    @Transactional
    public void procesarWebhook(String transmissionId, String transmissionTime,
            String certUrl, String authAlgo, String transmissionSig, String cuerpoCrudo) {
        if (!paypalClient.habilitado() || !paypalClient.webhookConfigurado()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Webhook de PayPal no configurado.");
        }
        if (estaVacio(transmissionId) || estaVacio(transmissionTime) || estaVacio(certUrl)
                || estaVacio(authAlgo) || estaVacio(transmissionSig)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Faltan cabeceras de verificacion de PayPal.");
        }

        JsonNode evento;
        try {
            evento = objectMapper.readTree(cuerpoCrudo);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Evento de PayPal invalido.");
        }
        String eventId = evento.path("id").asText(null);
        if (estaVacio(eventId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Evento de PayPal sin id.");
        }

        if (!paypalClient.verificarWebhook(transmissionId, transmissionTime, certUrl,
                authAlgo, transmissionSig, evento)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Firma de webhook invalida.");
        }

        Optional<EventoPaypal> existente = eventoPaypalRepository.findByPaypalEventId(eventId);
        if (existente.isPresent() && Boolean.TRUE.equals(existente.get().getProcesado())) {
            return;
        }

        EventoPaypal registro = existente.orElseGet(EventoPaypal::new);
        registro.setPaypalEventId(eventId);
        registro.setTipoEvento(evento.path("event_type").asText("DESCONOCIDO"));
        registro.setRecursoId(evento.path("resource").path("id").asText(null));
        registro.setPayload(objectMapper.convertValue(evento,
                new TypeReference<Map<String, Object>>() {}));
        registro = eventoPaypalRepository.save(registro);

        aplicarEvento(evento);

        registro.setProcesado(true);
        eventoPaypalRepository.save(registro);
    }

    private void aplicarEvento(JsonNode evento) {
        String tipo = evento.path("event_type").asText("");
        JsonNode recurso = evento.path("resource");
        switch (tipo) {
            case "BILLING.SUBSCRIPTION.CREATED", "BILLING.SUBSCRIPTION.UPDATED" ->
                    sincronizarSuscripcionDesdeRecurso(recurso, false);
            case "BILLING.SUBSCRIPTION.ACTIVATED", "BILLING.SUBSCRIPTION.RE-ACTIVATED" ->
                    actualizarEstadoSuscripcion(recurso, "ACTIVA");
            case "BILLING.SUBSCRIPTION.SUSPENDED" -> actualizarEstadoSuscripcion(recurso, "SUSPENDIDA");
            case "BILLING.SUBSCRIPTION.CANCELLED" -> actualizarEstadoSuscripcion(recurso, "CANCELADA");
            case "BILLING.SUBSCRIPTION.EXPIRED" -> actualizarEstadoSuscripcion(recurso, "VENCIDA");
            case "BILLING.SUBSCRIPTION.PAYMENT.FAILED" -> sincronizarSuscripcionDesdeRecurso(recurso, true);
            case "PAYMENT.SALE.COMPLETED" -> registrarPagoRecurrente(recurso);
            case "PAYMENT.SALE.DENIED" -> sincronizarSuscripcionDesdeRecurso(recurso, true);
            case "PAYMENT.SALE.PENDING" -> sincronizarSuscripcionDesdeRecurso(recurso, false);
            case "PAYMENT.SALE.REFUNDED", "PAYMENT.SALE.REVERSED" -> registrarReembolso(recurso);
            default -> log.debug("Evento PayPal sin accion: {}", tipo);
        }
    }

    private void actualizarEstadoSuscripcion(JsonNode recurso, String estado) {
        Suscripcion suscripcion = buscarSuscripcion(recurso);
        if (suscripcion == null) {
            log.warn("Webhook PayPal: suscripcion no encontrada para recurso {}",
                    recurso.path("id").asText());
            return;
        }
        suscripcion.setEstado(estado);
        if ("ACTIVA".equals(estado)) {
            if (suscripcion.getFechaInicio() == null) {
                suscripcion.setFechaInicio(LocalDateTime.now());
            }
            suscripcion.setInscripcionEstado("ACTIVA");
            LocalDate proximo = parseFecha(
                    recurso.path("billing_info").path("next_billing_time").asText(null));
            suscripcion.setProximoCobro(proximo != null
                    ? proximo
                    : calcularProximoCobro(suscripcion, LocalDate.now()));
        }
        if ("CANCELADA".equals(estado) || "VENCIDA".equals(estado)) {
            suscripcion.setFechaCancelacion(LocalDateTime.now());
            suscripcion.setProximoCobro(null);
        }
        suscripcionRepository.save(suscripcion);
    }

    private void registrarPagoRecurrente(JsonNode recurso) {
        String saleId = recurso.path("id").asText(null);
        if (estaVacio(saleId)) {
            log.warn("Webhook PayPal: pago recurrente sin id de venta");
            return;
        }
        String referencia = "PAYPAL_SALE:" + saleId;
        if (pagoRepository.existsByReferencia(referencia)) {
            return;
        }
        Suscripcion suscripcion = buscarSuscripcion(recurso);
        if (suscripcion == null) {
            log.warn("Webhook PayPal: pago recurrente sin suscripcion {}", saleId);
            return;
        }
        BigDecimal monto = new BigDecimal(
                recurso.path("amount").path("total").asText("0"));
        String moneda = recurso.path("amount").path("currency").asText("USD");
        registrarPago(suscripcion.getPacienteRunP(), monto, moneda, "PAYPAL",
                "SUSCRIPCION", suscripcion.getIdSuscripcion(), null, null, referencia);

        try {
            JsonNode actual = paypalClient.obtenerSuscripcion(suscripcion.getPaypalSubscriptionId());
            aplicarEstadoPayPal(suscripcion, actual);
            suscripcionRepository.save(suscripcion);
        } catch (PayPalApiException e) {
            suscripcion.setProximoCobro(calcularProximoCobro(suscripcion, LocalDate.now()));
            suscripcionRepository.save(suscripcion);
        }
    }

    private void registrarReembolso(JsonNode recurso) {
        String saleId = recurso.path("sale_id").asText(null);
        if (estaVacio(saleId)) {
            return;
        }
        pagoRepository.findFirstByReferencia("PAYPAL_SALE:" + saleId).ifPresent(pago -> {
            pago.setEstadoPagoIdEstado(idEstado("REEMBOLSADO"));
            pagoRepository.save(pago);
        });
    }

    private void sincronizarSuscripcionDesdeRecurso(JsonNode recurso, boolean falloPago) {
        Suscripcion suscripcion = buscarSuscripcion(recurso);
        if (suscripcion == null) {
            log.warn("Webhook PayPal: suscripcion no encontrada para sincronizar recurso {}",
                    recurso.path("id").asText());
            return;
        }
        if (estaVacio(suscripcion.getPaypalSubscriptionId())) {
            String id = recurso.path("id").asText(null);
            if (!estaVacio(id) && id.startsWith("I-")) {
                suscripcion.setPaypalSubscriptionId(id);
            }
        }
        if (!estaVacio(suscripcion.getPaypalSubscriptionId())) {
            try {
                JsonNode actual = paypalClient.obtenerSuscripcion(suscripcion.getPaypalSubscriptionId());
                aplicarEstadoPayPal(suscripcion, actual);
            } catch (PayPalApiException e) {
                log.warn("Webhook PayPal: no se pudo sincronizar la suscripcion {}: {}",
                        suscripcion.getPaypalSubscriptionId(), e.getMessage());
            }
        }
        if (falloPago) {
            int intentos = suscripcion.getIntentosFallidos() == null ? 0 : suscripcion.getIntentosFallidos();
            suscripcion.setIntentosFallidos(intentos + 1);
        }
        suscripcionRepository.save(suscripcion);
    }

    private Suscripcion buscarSuscripcion(JsonNode recurso) {
        String agreement = recurso.path("billing_agreement_id").asText(null);
        if (!estaVacio(agreement)) {
            Optional<Suscripcion> porAcuerdo = suscripcionRepository
                    .findByPaypalSubscriptionId(agreement);
            if (porAcuerdo.isPresent()) {
                return porAcuerdo.get();
            }
        }

        String custom = recurso.path("custom_id").asText("");
        if (custom.isBlank()) {
            custom = recurso.path("custom").asText("");
        }
        if (custom.startsWith("hy:")) {
            String[] partes = custom.split(":");
            if (partes.length >= 2) {
                try {
                    Optional<Suscripcion> porCustom = suscripcionRepository
                            .findById(Integer.valueOf(partes[1]));
                    if (porCustom.isPresent()) {
                        return porCustom.get();
                    }
                } catch (NumberFormatException ignored) {
                    // continua con la busqueda por id de PayPal
                }
            }
        }

        String id = recurso.path("id").asText(null);
        if (!estaVacio(id)) {
            return suscripcionRepository.findByPaypalSubscriptionId(id).orElse(null);
        }
        return null;
    }

    private void aplicarEstadoPayPal(Suscripcion suscripcion, JsonNode respuesta) {
        String estado = mapearEstado(respuesta.path("status").asText(""));
        suscripcion.setEstado(estado);
        if ("ACTIVA".equals(estado)) {
            if (suscripcion.getFechaInicio() == null) {
                suscripcion.setFechaInicio(LocalDateTime.now());
            }
            suscripcion.setInscripcionEstado("ACTIVA");
            LocalDate proximo = parseFecha(
                    respuesta.path("billing_info").path("next_billing_time").asText(null));
            suscripcion.setProximoCobro(proximo != null
                    ? proximo
                    : calcularProximoCobro(suscripcion, LocalDate.now()));
        }
        if ("CANCELADA".equals(estado) || "VENCIDA".equals(estado)) {
            suscripcion.setFechaCancelacion(LocalDateTime.now());
            suscripcion.setProximoCobro(null);
        }
    }

    private String mapearEstado(String estadoPayPal) {
        return switch (estadoPayPal == null ? "" : estadoPayPal.toUpperCase()) {
            case "ACTIVE" -> "ACTIVA";
            case "SUSPENDED" -> "SUSPENDIDA";
            case "CANCELLED" -> "CANCELADA";
            case "EXPIRED" -> "VENCIDA";
            default -> "PENDIENTE";
        };
    }

    // ─────────────── Helpers de negocio ───────────────

    private void prepararSuscripcionExistente(String run) {
        List<Suscripcion> existentes = suscripcionRepository
                .findByPacienteRunPOrderByCreadoEnDesc(run);
        for (Suscripcion existente : existentes) {
            String estado = existente.getEstado();
            if ("ACTIVA".equals(estado)) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Ya tienes un plan activo. Administra tu plan desde tu perfil.");
            }
            if ("PENDIENTE".equals(estado) || "SUSPENDIDA".equals(estado)) {
                if ("PAYPAL".equals(existente.getGateway())
                        && !estaVacio(existente.getPaypalSubscriptionId())) {
                    try {
                        paypalClient.cancelarSuscripcion(existente.getPaypalSubscriptionId(),
                                "Reemplazada por una nueva suscripcion");
                    } catch (PayPalApiException e) {
                        log.warn("No se pudo cancelar la suscripcion pendiente {}: {}",
                                existente.getPaypalSubscriptionId(), e.getMessage());
                    }
                }
                suscripcionRepository.delete(existente);
            }
        }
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

    private Suscripcion buscarSuscripcionPropia(AuthUser usuario, Integer id) {
        if (id == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Suscripcion invalida.");
        }
        Suscripcion suscripcion = suscripcionRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Suscripcion no encontrada."));
        validarPropiedad(usuario, suscripcion);
        return suscripcion;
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

    private Pago registrarPago(String run, BigDecimal monto, String moneda, String gateway,
            String tipo, Integer idSuscripcion, String orderId, String captureId,
            String referencia) {
        Pago pago = new Pago();
        pago.setMonto(monto);
        pago.setFecha(LocalDate.now());
        pago.setPacienteRunP(run);
        pago.setMetodoPagoIdMetodo(idMetodo("PAYPAL"));
        pago.setEstadoPagoIdEstado(idEstado("APROBADO"));
        pago.setMoneda(moneda);
        pago.setGateway(gateway);
        pago.setTipo(tipo);
        pago.setSuscripcionIdSuscripcion(idSuscripcion);
        pago.setPaypalOrderId(orderId);
        pago.setPaypalCaptureId(captureId);
        pago.setReferencia(referencia);
        return pagoRepository.save(pago);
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

    private SuscripcionResponse aRespuesta(Suscripcion suscripcion) {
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

    private PagoResponse aRespuestaPago(Pago pago) {
        String estado = pago.getEstadoPagoIdEstado() != null
                ? estadoPagoRepository.findById(pago.getEstadoPagoIdEstado())
                        .map(EstadoPago::getDescripcion)
                        .orElse(null)
                : null;
        return new PagoResponse(
                pago.getIdPago(),
                pago.getMonto(),
                pago.getMoneda(),
                pago.getFecha(),
                pago.getGateway(),
                pago.getTipo(),
                estado,
                pago.getReferencia(),
                pago.getPaypalOrderId(),
                pago.getPaypalCaptureId());
    }

    private LocalDate calcularProximoCobro(Suscripcion suscripcion, LocalDate base) {
        return "ANUAL".equals(suscripcion.getCiclo())
                ? base.plusYears(1)
                : base.plusMonths(1);
    }

    private LocalDate parseFecha(String valor) {
        if (estaVacio(valor)) {
            return null;
        }
        try {
            return LocalDate.parse(valor.substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }

    private String idDe(JsonNode respuesta, String que) {
        String id = respuesta != null ? respuesta.path("id").asText(null) : null;
        if (estaVacio(id)) {
            throw new PayPalApiException("PayPal no devolvio el id de " + que);
        }
        return id;
    }

    private String baseWeb() {
        if (webBaseUrl == null || webBaseUrl.isBlank()) {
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
