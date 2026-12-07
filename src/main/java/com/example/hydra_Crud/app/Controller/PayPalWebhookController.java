package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Service.PayPalClient;
import com.example.hydra_Crud.app.Service.PayPalService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/paypal")
@CrossOrigin("*")
public class PayPalWebhookController {

    private final PayPalService paypalService;
    private final PayPalClient paypalClient;

    public PayPalWebhookController(PayPalService paypalService, PayPalClient paypalClient) {
        this.paypalService = paypalService;
        this.paypalClient = paypalClient;
    }

    @GetMapping("/webhook")
    public Map<String, Object> estado() {
        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("status", "ok");
        respuesta.put("paypalEnabled", paypalClient.habilitado());
        respuesta.put("webhookConfigured", paypalClient.webhookConfigurado());
        respuesta.put("environment", paypalClient.entorno());
        return respuesta;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> webhook(
            @RequestHeader(value = "paypal-transmission-id", required = false) String transmissionId,
            @RequestHeader(value = "paypal-transmission-time", required = false) String transmissionTime,
            @RequestHeader(value = "paypal-cert-url", required = false) String certUrl,
            @RequestHeader(value = "paypal-auth-algo", required = false) String authAlgo,
            @RequestHeader(value = "paypal-transmission-sig", required = false) String transmissionSig,
            @RequestBody(required = false) String cuerpo) {
        paypalService.procesarWebhook(transmissionId, transmissionTime, certUrl,
                authAlgo, transmissionSig, cuerpo == null ? "" : cuerpo);
        return ResponseEntity.ok(Map.of("received", true));
    }
}
