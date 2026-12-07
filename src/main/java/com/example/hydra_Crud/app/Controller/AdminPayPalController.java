package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Service.PayPalService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/paypal")
@CrossOrigin("*")
public class AdminPayPalController {

    private final PayPalService paypalService;

    public AdminPayPalController(PayPalService paypalService) {
        this.paypalService = paypalService;
    }

    @PostMapping("/sincronizar-planes")
    public Map<String, Object> sincronizarPlanes() {
        return paypalService.sincronizarPlanes();
    }
}
