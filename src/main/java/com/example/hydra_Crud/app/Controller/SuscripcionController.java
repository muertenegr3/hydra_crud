package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.FinalizarInscripcionWebpayRequest;
import com.example.hydra_Crud.app.Dto.IniciarInscripcionWebpayRequest;
import com.example.hydra_Crud.app.Dto.IniciarInscripcionWebpayResponse;
import com.example.hydra_Crud.app.Dto.IniciarSuscripcionResponse;
import com.example.hydra_Crud.app.Dto.SuscripcionRequest;
import com.example.hydra_Crud.app.Dto.SuscripcionResponse;
import com.example.hydra_Crud.app.Dto.WebpayCobroResponse;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import com.example.hydra_Crud.app.Service.PayPalService;
import com.example.hydra_Crud.app.Service.WebpayService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/suscripciones")
@CrossOrigin("*")
public class SuscripcionController {

    private final PayPalService paypalService;
    private final WebpayService webpayService;
    private final SuscripcionRepository suscripcionRepository;

    public SuscripcionController(PayPalService paypalService, WebpayService webpayService,
            SuscripcionRepository suscripcionRepository) {
        this.paypalService = paypalService;
        this.webpayService = webpayService;
        this.suscripcionRepository = suscripcionRepository;
    }

    @PostMapping("/paypal/iniciar")
    public IniciarSuscripcionResponse iniciarPayPal(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestBody SuscripcionRequest request) {
        return paypalService.iniciarSuscripcion(usuario, request);
    }

    @PostMapping("/webpay/iniciar")
    public IniciarInscripcionWebpayResponse iniciarWebpay(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestBody IniciarInscripcionWebpayRequest request) {
        return webpayService.iniciarInscripcion(usuario, request);
    }

    @PostMapping("/webpay/finalizar")
    public WebpayCobroResponse finalizarWebpay(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestBody FinalizarInscripcionWebpayRequest request) {
        return webpayService.finalizarInscripcion(usuario, request);
    }

    @PostMapping("/webpay/{id}/cobrar")
    public WebpayCobroResponse cobrarWebpay(
            @AuthenticationPrincipal AuthUser usuario,
            @PathVariable Integer id) {
        return webpayService.cobrarAhora(usuario, id);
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
        if (esWebpay(id)) {
            return webpayService.obtenerSuscripcionResponse(usuario, id);
        }
        return paypalService.sincronizarSuscripcion(usuario, id);
    }

    @PostMapping("/{id}/cancelar")
    public SuscripcionResponse cancelar(
            @AuthenticationPrincipal AuthUser usuario,
            @PathVariable Integer id) {
        if (esWebpay(id)) {
            return webpayService.cancelarSuscripcion(usuario, id);
        }
        return paypalService.cancelarSuscripcion(usuario, id);
    }

    private boolean esWebpay(Integer id) {
        if (id == null) {
            return false;
        }
        return suscripcionRepository.findById(id)
                .map(Suscripcion::getGateway)
                .filter("WEBPAY"::equals)
                .isPresent();
    }
}
