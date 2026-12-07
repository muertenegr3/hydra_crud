package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.IniciarSuscripcionResponse;
import com.example.hydra_Crud.app.Dto.SuscripcionRequest;
import com.example.hydra_Crud.app.Dto.SuscripcionResponse;
import com.example.hydra_Crud.app.Service.PayPalService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/suscripciones")
@CrossOrigin("*")
public class SuscripcionController {

    private final PayPalService paypalService;

    public SuscripcionController(PayPalService paypalService) {
        this.paypalService = paypalService;
    }

    @PostMapping("/paypal/iniciar")
    public IniciarSuscripcionResponse iniciarPayPal(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestBody SuscripcionRequest request) {
        return paypalService.iniciarSuscripcion(usuario, request);
    }

    @GetMapping("/mia")
    public SuscripcionResponse miSuscripcion(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestParam(required = false) String pacienteRunP) {
        return paypalService.obtenerMia(usuario, pacienteRunP);
    }

    @PostMapping("/{id}/sincronizar")
    public SuscripcionResponse sincronizar(
            @AuthenticationPrincipal AuthUser usuario,
            @PathVariable Integer id) {
        return paypalService.sincronizarSuscripcion(usuario, id);
    }

    @PostMapping("/{id}/cancelar")
    public SuscripcionResponse cancelar(
            @AuthenticationPrincipal AuthUser usuario,
            @PathVariable Integer id) {
        return paypalService.cancelarSuscripcion(usuario, id);
    }
}
