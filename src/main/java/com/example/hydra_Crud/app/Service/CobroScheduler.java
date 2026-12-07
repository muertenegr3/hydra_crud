package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Repository.SuscripcionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class CobroScheduler {

    private static final Logger log = LoggerFactory.getLogger(CobroScheduler.class);

    private final SuscripcionRepository suscripcionRepository;
    private final PayPalService paypalService;

    public CobroScheduler(SuscripcionRepository suscripcionRepository,
            PayPalService paypalService) {
        this.suscripcionRepository = suscripcionRepository;
        this.paypalService = paypalService;
    }

    @Scheduled(cron = "0 0 8 * * *", zone = "America/Santiago")
    public void procesarCobrosDiarios() {
        LocalDate hoy = LocalDate.now();
        for (Suscripcion suscripcion : candidatas(hoy)) {
            if (!"PAYPAL".equals(suscripcion.getGateway())
                    || estaVacio(suscripcion.getPaypalSubscriptionId())) {
                continue;
            }
            try {
                paypalService.sincronizarSuscripcionSistema(suscripcion.getIdSuscripcion());
            } catch (RuntimeException e) {
                log.warn("CobroScheduler: error sincronizando la suscripcion PayPal {}: {}",
                        suscripcion.getIdSuscripcion(), e.getMessage());
            }
        }
    }

    private List<Suscripcion> candidatas(LocalDate hoy) {
        List<Suscripcion> candidatas = new ArrayList<>();
        candidatas.addAll(suscripcionRepository
                .findByEstadoAndProximoCobroLessThanEqualOrderByProximoCobroAsc("ACTIVA", hoy));
        candidatas.addAll(suscripcionRepository
                .findByEstadoAndProximoCobroLessThanEqualOrderByProximoCobroAsc("PENDIENTE", hoy));
        return candidatas;
    }

    private boolean estaVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
