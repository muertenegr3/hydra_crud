package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.CrearOrdenRequest;
import com.example.hydra_Crud.app.Dto.CrearOrdenResponse;
import com.example.hydra_Crud.app.Dto.PagoResponse;
import com.example.hydra_Crud.app.Service.PayPalService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pagos")
@CrossOrigin("*")
public class PagoController {

    private final PayPalService paypalService;

    public PagoController(PayPalService paypalService) {
        this.paypalService = paypalService;
    }

    @PostMapping("/orden")
    public CrearOrdenResponse crearOrden(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestBody CrearOrdenRequest request) {
        return paypalService.crearOrden(usuario, request);
    }

    @PostMapping("/orden/{orderId}/capturar")
    public PagoResponse capturarOrden(
            @AuthenticationPrincipal AuthUser usuario,
            @PathVariable String orderId,
            @RequestParam(required = false) String pacienteRunP) {
        return paypalService.capturarOrden(usuario, orderId, pacienteRunP);
    }

    @GetMapping("/mios")
    public List<PagoResponse> pagosMios(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestParam(required = false) String pacienteRunP) {
        return paypalService.listarPagosMios(usuario, pacienteRunP);
    }
}
