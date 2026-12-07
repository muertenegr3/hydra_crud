package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Dto.PagosConfigResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pagos")
@CrossOrigin("*")
public class PagoConfigController {

    private final String paypalClientId;
    private final String paypalCurrency;
    private final String paypalEnv;
    private final boolean paypalEnabled;
    private final boolean webpayEnabled;

    public PagoConfigController(
            @Value("${app.paypal.client-id:}") String paypalClientId,
            @Value("${app.paypal.client-secret:}") String paypalClientSecret,
            @Value("${app.paypal.currency:USD}") String paypalCurrency,
            @Value("${app.paypal.env:sandbox}") String paypalEnv,
            @Value("${app.webpay.env:integration}") String webpayEnv,
            @Value("${app.webpay.mall-commerce-code:}") String webpayMallCode) {
        this.paypalClientId = paypalClientId;
        this.paypalCurrency = paypalCurrency;
        this.paypalEnv = paypalEnv;
        this.paypalEnabled = paypalClientId != null && !paypalClientId.isBlank()
                && paypalClientSecret != null && !paypalClientSecret.isBlank();
        this.webpayEnabled = (webpayMallCode != null && !webpayMallCode.isBlank())
                || "integration".equalsIgnoreCase(webpayEnv);
    }

    @GetMapping("/config")
    public PagosConfigResponse config() {
        return new PagosConfigResponse(
                paypalClientId,
                paypalCurrency,
                paypalEnv,
                paypalEnabled,
                webpayEnabled,
                List.of("USD", "CLP")
        );
    }
}
