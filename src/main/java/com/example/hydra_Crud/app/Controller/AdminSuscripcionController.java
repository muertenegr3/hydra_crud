package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.app.Dto.SuscripcionResponse;
import com.example.hydra_Crud.app.Service.WebpayService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/suscripciones")
@CrossOrigin("*")
public class AdminSuscripcionController {

    private final WebpayService webpayService;

    public AdminSuscripcionController(WebpayService webpayService) {
        this.webpayService = webpayService;
    }

    @PostMapping("/{id}/cobrar")
    public SuscripcionResponse cobrar(
            @PathVariable Integer id) {
        return webpayService.cobrarAdministrativo(id);
    }
}
