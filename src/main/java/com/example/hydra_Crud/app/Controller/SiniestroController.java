package com.example.hydra_Crud.app.Controller;

import com.example.hydra_Crud.Config.AuthUser;
import com.example.hydra_Crud.app.Dto.ActualizarSiniestroRequest;
import com.example.hydra_Crud.app.Dto.SiniestroResponse;
import com.example.hydra_Crud.app.Service.SiniestroService;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api")
@CrossOrigin("*")
public class SiniestroController {

    private final SiniestroService siniestroService;

    public SiniestroController(SiniestroService siniestroService) {
        this.siniestroService = siniestroService;
    }

    @PostMapping(value = "/siniestros", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SiniestroResponse crear(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestParam(required = false) String pacienteRunP,
            @RequestParam String tipo,
            @RequestParam String descripcion,
            @RequestParam(required = false) Integer montoEstimadoClp,
            @RequestParam(required = false) BigDecimal montoEstimadoUsd,
            @RequestParam(value = "fotos", required = false) List<MultipartFile> fotos) {
        return siniestroService.crear(usuario, pacienteRunP, tipo, descripcion,
                montoEstimadoClp, montoEstimadoUsd, fotos);
    }

    @GetMapping("/siniestros/mios")
    public List<SiniestroResponse> mios(
            @AuthenticationPrincipal AuthUser usuario,
            @RequestParam(required = false) String pacienteRunP) {
        return siniestroService.listarMios(usuario, pacienteRunP);
    }

    @GetMapping("/admin/siniestros")
    public List<SiniestroResponse> listarAdmin() {
        return siniestroService.listarAdmin();
    }

    @PatchMapping("/admin/siniestros/{id}")
    public SiniestroResponse actualizarAdmin(
            @AuthenticationPrincipal AuthUser usuario,
            @PathVariable Integer id,
            @RequestBody ActualizarSiniestroRequest request) {
        return siniestroService.actualizarAdmin(usuario, id, request);
    }
}
