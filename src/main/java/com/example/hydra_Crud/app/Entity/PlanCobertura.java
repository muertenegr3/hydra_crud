package com.example.hydra_Crud.app.Entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "plan_cobertura")
public class PlanCobertura {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cobertura")
    private Integer idCobertura;

    @Column(name = "plan_id_plan", nullable = false)
    private Integer planIdPlan;

    @Column(name = "tipo", length = 20, nullable = false)
    private String tipo;

    @Column(name = "descripcion", nullable = false, columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "eventos_por_anio")
    private Integer eventosPorAnio;

    @Column(name = "deducible_usd", nullable = false)
    private BigDecimal deducibleUsd = BigDecimal.ZERO;

    @Column(name = "deducible_clp", nullable = false)
    private Integer deducibleClp = 0;

    @Column(name = "limite_usd")
    private BigDecimal limiteUsd;

    @Column(name = "limite_clp")
    private Integer limiteClp;

    @Column(name = "activo", nullable = false)
    private Boolean activo = true;

    @PrePersist
    public void prePersist() {
        if (deducibleUsd == null) {
            deducibleUsd = BigDecimal.ZERO;
        }
        if (deducibleClp == null) {
            deducibleClp = 0;
        }
        if (activo == null) {
            activo = true;
        }
    }

    public Integer getIdCobertura() { return idCobertura; }
    public void setIdCobertura(Integer idCobertura) { this.idCobertura = idCobertura; }

    public Integer getPlanIdPlan() { return planIdPlan; }
    public void setPlanIdPlan(Integer planIdPlan) { this.planIdPlan = planIdPlan; }

    public String getTipo() { return tipo; }
    public void setTipo(String tipo) {
        this.tipo = tipo != null ? tipo.trim().toUpperCase() : null;
    }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public Integer getEventosPorAnio() { return eventosPorAnio; }
    public void setEventosPorAnio(Integer eventosPorAnio) { this.eventosPorAnio = eventosPorAnio; }

    public BigDecimal getDeducibleUsd() { return deducibleUsd; }
    public void setDeducibleUsd(BigDecimal deducibleUsd) { this.deducibleUsd = deducibleUsd; }

    public Integer getDeducibleClp() { return deducibleClp; }
    public void setDeducibleClp(Integer deducibleClp) { this.deducibleClp = deducibleClp; }

    public BigDecimal getLimiteUsd() { return limiteUsd; }
    public void setLimiteUsd(BigDecimal limiteUsd) { this.limiteUsd = limiteUsd; }

    public Integer getLimiteClp() { return limiteClp; }
    public void setLimiteClp(Integer limiteClp) { this.limiteClp = limiteClp; }

    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }
}
