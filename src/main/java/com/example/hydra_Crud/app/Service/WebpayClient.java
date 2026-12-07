package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Exception.WebpayApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class WebpayClient {

    private static final Logger log = LoggerFactory.getLogger(WebpayClient.class);

    private static final String MALL_INTEGRACION = "597055555541";
    private static final String TIENDA_INTEGRACION = "597055555542";
    private static final String API_KEY_INTEGRACION =
            "579B532A7440BB0C9079DED94D31EA1615BACEB56610332264630D42D0A36B1C";

    private final RestClient http;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String entorno;
    private final String mallCommerceCode;
    private final String storeCommerceCode;
    private final String apiKey;

    public WebpayClient(
            ObjectMapper objectMapper,
            @Value("${app.webpay.env:integration}") String env,
            @Value("${app.webpay.mall-commerce-code:}") String mallCommerceCode,
            @Value("${app.webpay.store-commerce-code:}") String storeCommerceCode,
            @Value("${app.webpay.api-key:}") String apiKey) {
        this.objectMapper = objectMapper;
        this.entorno = "production".equalsIgnoreCase(env) ? "production" : "integration";
        boolean integracion = "integration".equals(this.entorno);
        this.mallCommerceCode = primeroNoVacio(mallCommerceCode,
                integracion ? MALL_INTEGRACION : "");
        this.storeCommerceCode = primeroNoVacio(storeCommerceCode,
                integracion ? TIENDA_INTEGRACION : "");
        this.apiKey = primeroNoVacio(apiKey, integracion ? API_KEY_INTEGRACION : "");
        this.baseUrl = integracion
                ? "https://webpay3gint.transbank.cl/rswebpaytransaction/api/oneclick/v1.2"
                : "https://webpay3g.transbank.cl/rswebpaytransaction/api/oneclick/v1.2";

        HttpClient jdk = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(jdk);
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    public boolean habilitado() {
        return !estaVacio(mallCommerceCode) && !estaVacio(storeCommerceCode) && !estaVacio(apiKey);
    }

    public String entorno() {
        return entorno;
    }

    public JsonNode iniciarInscripcion(String username, String email, String responseUrl) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("username", username);
        cuerpo.put("email", email);
        cuerpo.put("response_url", responseUrl);
        return postJson("/inscriptions", cuerpo);
    }

    public JsonNode finalizarInscripcion(String token) {
        return putJson("/inscriptions/" + token, Map.of());
    }

    public JsonNode cobrar(String username, String tbkUser, String parentBuyOrder,
            String childBuyOrder, int montoClp) {
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("commerce_code", storeCommerceCode);
        detalle.put("buy_order", childBuyOrder);
        detalle.put("amount", montoClp);

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("username", username);
        cuerpo.put("tbk_user", tbkUser);
        cuerpo.put("buy_order", parentBuyOrder);
        cuerpo.put("details", List.of(detalle));
        return postJson("/transactions", cuerpo);
    }

    public JsonNode removerInscripcion(String username, String tbkUser) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("username", username);
        cuerpo.put("tbk_user", tbkUser);
        return deleteJson("/inscriptions", cuerpo);
    }

    private JsonNode postJson(String ruta, Object cuerpo) {
        return enviarJson(HttpMethod.POST, ruta, cuerpo);
    }

    private JsonNode putJson(String ruta, Object cuerpo) {
        return enviarJson(HttpMethod.PUT, ruta, cuerpo);
    }

    private JsonNode deleteJson(String ruta, Object cuerpo) {
        return enviarJson(HttpMethod.DELETE, ruta, cuerpo);
    }

    private JsonNode enviarJson(HttpMethod metodo, String ruta, Object cuerpo) {
        try {
            String json = serializar(cuerpo);
            String respuesta = http.method(metodo)
                    .uri(baseUrl + ruta)
                    .headers(this::headersAuth)
                    .body(json)
                    .retrieve()
                    .body(String.class);
            return leerJson(respuesta);
        } catch (RestClientResponseException e) {
            throw error("Webpay rechazo la operacion " + ruta, e);
        } catch (WebpayApiException e) {
            throw e;
        } catch (Exception e) {
            throw new WebpayApiException("No se pudo procesar la respuesta de Webpay", e);
        }
    }

    private void headersAuth(HttpHeaders headers) {
        headers.set("Tbk-Api-Key-Id", mallCommerceCode);
        headers.set("Tbk-Api-Key-Secret", apiKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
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
            throw new WebpayApiException("No se pudo serializar la solicitud a Webpay", e);
        }
    }

    private JsonNode leerJson(String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(cuerpo);
        } catch (Exception e) {
            throw new WebpayApiException("No se pudo leer la respuesta de Webpay", e);
        }
    }

    private WebpayApiException error(String mensaje, RestClientResponseException e) {
        log.warn("{} status={} body={}", mensaje, e.getStatusCode().value(),
                e.getResponseBodyAsString());
        return new WebpayApiException(mensaje, e);
    }

    private static String primeroNoVacio(String valor, String respaldo) {
        return valor != null && !valor.isBlank() ? valor.trim() : respaldo;
    }

    private static boolean estaVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
