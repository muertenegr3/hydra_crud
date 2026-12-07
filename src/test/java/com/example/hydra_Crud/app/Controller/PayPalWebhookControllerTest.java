package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Service.PayPalClient;
import com.example.hydra_Crud.app.Service.PayPalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PayPalWebhookControllerTest {

    private PayPalService paypalService;
    private PayPalClient paypalClient;
    private PayPalWebhookController controller;

    @BeforeEach
    void setUp() {
        paypalService = mock(PayPalService.class);
        paypalClient = mock(PayPalClient.class);
        controller = new PayPalWebhookController(paypalService, paypalClient);
    }

    @Test
    void estadoExponeConfiguracionSinSecretos() {
        when(paypalClient.habilitado()).thenReturn(true);
        when(paypalClient.webhookConfigurado()).thenReturn(false);
        when(paypalClient.entorno()).thenReturn("sandbox");

        Map<String, Object> respuesta = controller.estado();

        assertEquals("ok", respuesta.get("status"));
        assertEquals(Boolean.TRUE, respuesta.get("paypalEnabled"));
        assertEquals(Boolean.FALSE, respuesta.get("webhookConfigured"));
        assertEquals("sandbox", respuesta.get("environment"));
        assertFalse(respuesta.containsKey("clientId"));
        assertFalse(respuesta.containsKey("clientSecret"));
        assertFalse(respuesta.containsKey("webhookId"));
    }

    @Test
    void webhookDelegaAlServicioYNormalizaCuerpoNulo() {
        ResponseEntity<Map<String, Object>> respuesta = controller.webhook(
                "tx", "2026-12-06T00:00:00Z", "https://example.com/cert",
                "SHA256withRSA", "sig", null);

        assertEquals(200, respuesta.getStatusCode().value());
        assertNotNull(respuesta.getBody());
        assertEquals(Boolean.TRUE, respuesta.getBody().get("received"));
        verify(paypalService).procesarWebhook(
                eq("tx"), eq("2026-12-06T00:00:00Z"), eq("https://example.com/cert"),
                eq("SHA256withRSA"), eq("sig"), eq(""));
        assertTrue(respuesta.getBody().containsKey("received"));
    }
}
