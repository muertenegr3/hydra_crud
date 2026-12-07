package com.example.hydra_Crud.app.Service;

import com.example.hydra_Crud.app.Entity.Paciente;
import com.example.hydra_Crud.app.Entity.Suscripcion;
import com.example.hydra_Crud.app.Repository.PacienteRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class PagoNotificacionService {

    private static final Logger log = LoggerFactory.getLogger(PagoNotificacionService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final PacienteRepository pacienteRepository;

    @Value("${app.recetas.mail-from:no-reply@hydra.cl}")
    private String mailFrom;

    @Value("${spring.mail.host:}")
    private String mailHost;

    public PagoNotificacionService(ObjectProvider<JavaMailSender> mailSenderProvider,
            PacienteRepository pacienteRepository) {
        this.mailSenderProvider = mailSenderProvider;
        this.pacienteRepository = pacienteRepository;
    }

    public void cobroAprobado(Suscripcion suscripcion) {
        enviar(suscripcion, "Hydra: pago de tu plan confirmado",
                "Tu pago del plan " + suscripcion.getCiclo() + " fue confirmado. "
                        + "Tu próximo cobro será el " + suscripcion.getProximoCobro() + ".");
    }

    public void cobroFallido(Suscripcion suscripcion) {
        enviar(suscripcion, "Hydra: no pudimos procesar el pago de tu plan",
                "Intentaremos cobrar nuevamente el " + suscripcion.getProximoCobro()
                        + ". Revisa que tu tarjeta tenga saldo o actualiza tu medio de pago en tu portal.");
    }

    public void suspendida(Suscripcion suscripcion) {
        enviar(suscripcion, "Hydra: tu plan quedó suspendido por falta de pago",
                "Tu suscripción quedó suspendida tras varios intentos de cobro fallidos. "
                        + "Puedes reactivarla o contratar un plan desde tu portal.");
    }

    private boolean enviar(Suscripcion suscripcion, String asunto, String texto) {
        if (suscripcion == null) {
            return false;
        }
        String correo = resolverCorreo(suscripcion);
        if (!esCorreoValido(correo)) {
            log.warn("PagoNotificacion: sin correo válido para la suscripción {}", suscripcion.getIdSuscripcion());
            return false;
        }
        if (mailHost == null || mailHost.isBlank()) {
            log.warn("PagoNotificacion: SMTP no configurado; no se envía correo");
            return false;
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("PagoNotificacion: JavaMailSender no disponible");
            return false;
        }
        try {
            MimeMessage mensaje = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, false, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(correo);
            helper.setSubject(asunto);
            helper.setText(texto, false);
            sender.send(mensaje);
            return true;
        } catch (Exception e) {
            log.warn("PagoNotificacion: error enviando correo suscripcion {}: {}",
                    suscripcion.getIdSuscripcion(), e.getMessage());
            return false;
        }
    }

    private String resolverCorreo(Suscripcion suscripcion) {
        String porPaciente = correoDeRun(suscripcion.getPacienteRunP());
        if (esCorreoValido(porPaciente)) {
            return porPaciente;
        }
        return correoDeRun(suscripcion.getFamiliarRun());
    }

    private String correoDeRun(String run) {
        if (run == null || run.isBlank()) {
            return null;
        }
        Optional<Paciente> paciente = pacienteRepository.findById(run.trim());
        return paciente.map(Paciente::getCorreo).orElse(null);
    }

    private boolean esCorreoValido(String correo) {
        return correo != null && correo.contains("@");
    }
}
