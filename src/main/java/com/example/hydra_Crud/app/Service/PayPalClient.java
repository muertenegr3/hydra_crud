package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Exception.PayPalApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cliente HTTP de bajo nivel para la API REST de PayPal.
 * Obtiene y cachea el access token OAuth2 y expone las operaciones
 * necesarias para ordenes, suscripciones y webhooks.
 */
@Service
public class PayPalClient {

    private static final Logger log = LoggerFactory.getLogger(PayPalClient.class);
    private static final String MONEDA = "USD";

    private final RestClient http;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String entorno;
    private final String clientId;
    private final String clientSecret;
    private final String webhookId;

    private String cachedToken;
    private Instant tokenExpira = Instant.EPOCH;

    public PayPalClient(
            ObjectMapper objectMapper,
            @Value("${app.paypal.env:sandbox}") String env,
            @Value("${app.paypal.client-id:}") String clientId,
            @Value("${app.paypal.client-secret:}") String clientSecret,
            @Value("${app.paypal.webhook-id:}") String webhookId) {
        this.objectMapper = objectMapper;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.webhookId = webhookId;
        this.entorno = "live".equalsIgnoreCase(env) ? "live" : "sandbox";
        this.baseUrl = "live".equals(this.entorno)
                ? "https://api-m.paypal.com"
                : "https://api-m.sandbox.paypal.com";

        HttpClient jdk = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(jdk);
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    public boolean habilitado() {
        return clientId != null && !clientId.isBlank()
                && clientSecret != null && !clientSecret.isBlank();
    }

    public boolean webhookConfigurado() {
        return webhookId != null && !webhookId.isBlank();
    }

    public String entorno() {
        return entorno;
    }

    public synchronized String token() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpira)) {
            return cachedToken;
        }
        if (!habilitado()) {
            throw new PayPalApiException("PayPal no esta configurado");
        }

        String basic = Base64.getEncoder()
                .encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");

        try {
            String cuerpo = http.post()
                    .uri(baseUrl + "/v1/oauth2/token")
                    .header(HttpHeaders.AUTHORIZATION, "Basic " + basic)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(String.class);

            JsonNode respuesta = leerJson(cuerpo);
            String token = respuesta != null ? respuesta.path("access_token").asText(null) : null;
            if (token == null || token.isBlank()) {
                throw new PayPalApiException("PayPal no devolvio access_token");
            }
            long expira = respuesta.path("expires_in").asLong(300);
            cachedToken = token;
            tokenExpira = Instant.now().plusSeconds(Math.max(60, expira - 60));
            return token;
        } catch (RestClientResponseException e) {
            throw error("No se pudo autenticar con PayPal", e);
        }
    }

    // ─────────────── Ordenes (pago puntual) ───────────────

    public JsonNode crearOrden(String customId, String descripcion, BigDecimal monto,
            String returnUrl, String cancelUrl) {
        Map<String, Object> amount = new LinkedHashMap<>();
        amount.put("currency_code", MONEDA);
        amount.put("value", monto.setScale(2, RoundingMode.HALF_UP).toPlainString());

        Map<String, Object> unidad = new LinkedHashMap<>();
        unidad.put("custom_id", customId);
        unidad.put("description", descripcion);
        unidad.put("amount", amount);

        Map<String, Object> contexto = new LinkedHashMap<>();
        contexto.put("brand_name", "Hydra");
        contexto.put("locale", "es-CL");
        contexto.put("shipping_preference", "NO_SHIPPING");
        contexto.put("user_action", "PAY_NOW");
        contexto.put("return_url", returnUrl);
        contexto.put("cancel_url", cancelUrl);

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("intent", "CAPTURE");
        cuerpo.put("purchase_units", List.of(unidad));
        cuerpo.put("application_context", contexto);

        return postJson("/v2/checkout/orders", cuerpo);
    }

    public JsonNode obtenerOrden(String orderId) {
        return getJson("/v2/checkout/orders/" + orderId);
    }

    public JsonNode capturarOrden(String orderId) {
        return postJson("/v2/checkout/orders/" + orderId + "/capture", Map.of());
    }

    // ─────────────── Suscripciones ───────────────

    public JsonNode crearProducto(String nombre, String descripcion) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("name", recortar(nombre, 127));
        cuerpo.put("description", recortar(descripcion, 127));
        cuerpo.put("type", "SERVICE");
        return postJson("/v1/catalogs/products", cuerpo);
    }

    public JsonNode crearPlanBilling(String productId, String nombre, String descripcion,
            BigDecimal precio, String intervalo) {
        Map<String, Object> precioFijo = new LinkedHashMap<>();
        precioFijo.put("value", precio.setScale(2, RoundingMode.HALF_UP).toPlainString());
        precioFijo.put("currency_code", MONEDA);

        Map<String, Object> frecuencia = new LinkedHashMap<>();
        frecuencia.put("interval_unit", intervalo);
        frecuencia.put("interval_count", 1);

        Map<String, Object> ciclo = new LinkedHashMap<>();
        ciclo.put("frequency", frecuencia);
        ciclo.put("tenure_type", "REGULAR");
        ciclo.put("sequence", 1);
        ciclo.put("total_cycles", 0);
        ciclo.put("pricing_scheme", Map.of("fixed_price", precioFijo));

        Map<String, Object> preferencias = new LinkedHashMap<>();
        preferencias.put("auto_bill_outstanding", true);
        preferencias.put("setup_fee", Map.of("value", "0.00", "currency_code", MONEDA));
        preferencias.put("setup_fee_failure_action", "CONTINUE");
        preferencias.put("payment_failure_threshold", 3);

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("product_id", productId);
        cuerpo.put("name", recortar(nombre, 127));
        cuerpo.put("description", recortar(descripcion, 127));
        cuerpo.put("status", "ACTIVE");
        cuerpo.put("billing_cycles", List.of(ciclo));
        cuerpo.put("payment_preferences", preferencias);

        return postJson("/v1/billing/plans", cuerpo);
    }

    public JsonNode crearSuscripcion(String paypalPlanId, String customId,
            String returnUrl, String cancelUrl) {
        Map<String, Object> contexto = new LinkedHashMap<>();
        contexto.put("brand_name", "Hydra");
        contexto.put("locale", "es-CL");
        contexto.put("shipping_preference", "NO_SHIPPING");
        contexto.put("user_action", "SUBSCRIBE_NOW");
        contexto.put("return_url", returnUrl);
        contexto.put("cancel_url", cancelUrl);

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("plan_id", paypalPlanId);
        cuerpo.put("custom_id", customId);
        cuerpo.put("application_context", contexto);

        return postJson("/v1/billing/subscriptions", cuerpo);
    }

    public JsonNode obtenerSuscripcion(String paypalSubscriptionId) {
        return getJson("/v1/billing/subscriptions/" + paypalSubscriptionId);
    }

    public void cancelarSuscripcion(String paypalSubscriptionId, String motivo) {
        postVoid("/v1/billing/subscriptions/" + paypalSubscriptionId + "/cancel",
                Map.of("reason", motivo == null || motivo.isBlank()
                        ? "Cancelada por el paciente"
                        : motivo));
    }

    // ─────────────── Webhooks ───────────────

    public boolean verificarWebhook(String transmissionId, String transmissionTime,
            String certUrl, String authAlgo, String transmissionSig, JsonNode evento) {
        if (!webhookConfigurado()) {
            throw new PayPalApiException("Webhook de PayPal no configurado");
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("transmission_id", transmissionId);
        cuerpo.put("transmission_time", transmissionTime);
        cuerpo.put("cert_url", certUrl);
        cuerpo.put("auth_algo", authAlgo);
        cuerpo.put("transmission_sig", transmissionSig);
        cuerpo.put("webhook_id", webhookId);
        cuerpo.put("webhook_event", evento);

        JsonNode respuesta = postJson("/v1/notifications/verify-webhook-signature", cuerpo);
        return respuesta != null
                && "SUCCESS".equalsIgnoreCase(respuesta.path("verification_status").asText());
    }

    public String approvalUrl(JsonNode respuesta) {
        if (respuesta == null) {
            return null;
        }
        for (JsonNode link : respuesta.path("links")) {
            if ("approve".equalsIgnoreCase(link.path("rel").asText())) {
                return link.path("href").asText(null);
            }
        }
        return null;
    }

    // ─────────────── Helpers HTTP ───────────────

    private JsonNode postJson(String ruta, Object cuerpo) {
        try {
            String json = serializar(cuerpo);
            String respuesta = http.post()
                    .uri(baseUrl + ruta)
                    .headers(this::headersAuth)
                    .body(json)
                    .retrieve()
                    .body(String.class);
            return leerJson(respuesta);
        } catch (RestClientResponseException e) {
            throw error("PayPal rechazo la operacion " + ruta, e);
        } catch (Exception e) {
            throw new PayPalApiException("No se pudo procesar la respuesta de PayPal", e);
        }
    }

    private void postVoid(String ruta, Object cuerpo) {
        try {
            String json = serializar(cuerpo);
            http.post()
                    .uri(baseUrl + ruta)
                    .headers(this::headersAuth)
                    .body(json)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw error("PayPal rechazo la operacion " + ruta, e);
        } catch (Exception e) {
            throw new PayPalApiException("No se pudo procesar la respuesta de PayPal", e);
        }
    }

    private JsonNode getJson(String ruta) {
        try {
            String respuesta = http.get()
                    .uri(baseUrl + ruta)
                    .headers(this::headersAuth)
                    .retrieve()
                    .body(String.class);
            return leerJson(respuesta);
        } catch (RestClientResponseException e) {
            throw error("PayPal rechazo la operacion " + ruta, e);
        } catch (Exception e) {
            throw new PayPalApiException("No se pudo procesar la respuesta de PayPal", e);
        }
    }

    private String serializar(Object cuerpo) {
        if (cuerpo == null) {
            return "{}";
        }
        if (cuerpo instanceof String texto) {
            return texto;
        }
        try {
            return objectMapper.writeValueAsString(cuerpo);
        } catch (Exception e) {
            throw new PayPalApiException("No se pudo serializar la solicitud a PayPal", e);
        }
    }

    private JsonNode leerJson(String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(cuerpo);
        } catch (Exception e) {
            throw new PayPalApiException("No se pudo leer la respuesta de PayPal", e);
        }
    }

    private void headersAuth(HttpHeaders headers) {
        headers.setBearerAuth(token());
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
    }

    private PayPalApiException error(String mensaje, RestClientResponseException e) {
        log.warn("{} status={} body={}", mensaje, e.getStatusCode().value(),
                e.getResponseBodyAsString());
        return new PayPalApiException(mensaje, e);
    }

    private static String recortar(String valor, int max) {
        if (valor == null || valor.isBlank()) {
            return "Plan de proteccion Hydra";
        }
        String limpio = valor.trim();
        return limpio.length() > max ? limpio.substring(0, max) : limpio;
    }
}
