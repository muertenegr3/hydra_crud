package com.example.hydra_Crud.app.Entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "suscripcion")
public class Suscripcion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_suscripcion")
    private Integer idSuscripcion;

    @Column(name = "paciente_run_p", length = 1000, nullable = false)
    private String pacienteRunP;

    @Column(name = "familiar_run", length = 1000)
    private String familiarRun;

    @Column(name = "plan_id_plan", nullable = false)
    private Integer planIdPlan;

    @Column(name = "ciclo", length = 10, nullable = false)
    private String ciclo;

    @Column(name = "gateway", length = 20, nullable = false)
    private String gateway;

    @Column(name = "moneda", length = 3, nullable = false)
    private String moneda;

    @Column(name = "estado", length = 20, nullable = false)
    private String estado = "PENDIENTE";

    @Column(name = "paypal_subscription_id", length = 100, unique = true)
    private String paypalSubscriptionId;

    @Column(name = "tbk_username", length = 40)
    private String tbkUsername;

    @Column(name = "tbk_user", length = 40)
    private String tbkUser;

    @Column(name = "tarjeta_tipo", length = 15)
    private String tarjetaTipo;

    @Column(name = "tarjeta_ultimos4", length = 4)
    private String tarjetaUltimos4;

    @Column(name = "inscripcion_estado", length = 20, nullable = false)
    private String inscripcionEstado = "PENDIENTE";

    @Column(name = "fecha_inicio")
    private LocalDateTime fechaInicio;

    @Column(name = "proximo_cobro")
    private LocalDate proximoCobro;

    @Column(name = "intentos_fallidos", nullable = false)
    private Integer intentosFallidos = 0;

    @Column(name = "fecha_cancelacion")
    private LocalDateTime fechaCancelacion;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private LocalDateTime actualizadoEn;

    @PrePersist
    public void prePersist() {
        LocalDateTime ahora = LocalDateTime.now();
        if (creadoEn == null) {
            creadoEn = ahora;
        }
        actualizadoEn = ahora;
        if (estado == null) {
            estado = "PENDIENTE";
        }
        if (inscripcionEstado == null) {
            inscripcionEstado = "PENDIENTE";
        }
        if (intentosFallidos == null) {
            intentosFallidos = 0;
        }
    }

    @PreUpdate
    public void preUpdate() {
        actualizadoEn = LocalDateTime.now();
    }

    public Integer getIdSuscripcion() { return idSuscripcion; }
    public void setIdSuscripcion(Integer idSuscripcion) { this.idSuscripcion = idSuscripcion; }

    public String getPacienteRunP() { return pacienteRunP; }
    public void setPacienteRunP(String pacienteRunP) {
        this.pacienteRunP = pacienteRunP != null ? pacienteRunP.toLowerCase().trim() : null;
    }

    public String getFamiliarRun() { return familiarRun; }
    public void setFamiliarRun(String familiarRun) {
        this.familiarRun = familiarRun != null ? familiarRun.toLowerCase().trim() : null;
    }

    public Integer getPlanIdPlan() { return planIdPlan; }
    public void setPlanIdPlan(Integer planIdPlan) { this.planIdPlan = planIdPlan; }

    public String getCiclo() { return ciclo; }
    public void setCiclo(String ciclo) {
        this.ciclo = ciclo != null ? ciclo.trim().toUpperCase() : null;
    }

    public String getGateway() { return gateway; }
    public void setGateway(String gateway) {
        this.gateway = gateway != null ? gateway.trim().toUpperCase() : null;
    }

    public String getMoneda() { return moneda; }
    public void setMoneda(String moneda) {
        this.moneda = moneda != null ? moneda.trim().toUpperCase() : null;
    }

    public String getEstado() { return estado; }
    public void setEstado(String estado) {
        this.estado = estado != null ? estado.trim().toUpperCase() : null;
    }

    public String getPaypalSubscriptionId() { return paypalSubscriptionId; }
    public void setPaypalSubscriptionId(String paypalSubscriptionId) {
        this.paypalSubscriptionId = paypalSubscriptionId;
    }

    public String getTbkUsername() { return tbkUsername; }
    public void setTbkUsername(String tbkUsername) { this.tbkUsername = tbkUsername; }

    public String getTbkUser() { return tbkUser; }
    public void setTbkUser(String tbkUser) { this.tbkUser = tbkUser; }

    public String getTarjetaTipo() { return tarjetaTipo; }
    public void setTarjetaTipo(String tarjetaTipo) { this.tarjetaTipo = tarjetaTipo; }

    public String getTarjetaUltimos4() { return tarjetaUltimos4; }
    public void setTarjetaUltimos4(String tarjetaUltimos4) { this.tarjetaUltimos4 = tarjetaUltimos4; }

    public String getInscripcionEstado() { return inscripcionEstado; }
    public void setInscripcionEstado(String inscripcionEstado) {
        this.inscripcionEstado = inscripcionEstado != null ? inscripcionEstado.trim().toUpperCase() : null;
    }

    public LocalDateTime getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDateTime fechaInicio) { this.fechaInicio = fechaInicio; }

    public LocalDate getProximoCobro() { return proximoCobro; }
    public void setProximoCobro(LocalDate proximoCobro) { this.proximoCobro = proximoCobro; }

    public Integer getIntentosFallidos() { return intentosFallidos; }
    public void setIntentosFallidos(Integer intentosFallidos) { this.intentosFallidos = intentosFallidos; }

    public LocalDateTime getFechaCancelacion() { return fechaCancelacion; }
    public void setFechaCancelacion(LocalDateTime fechaCancelacion) { this.fechaCancelacion = fechaCancelacion; }

    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }

    public LocalDateTime getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(LocalDateTime actualizadoEn) { this.actualizadoEn = actualizadoEn; }
}
