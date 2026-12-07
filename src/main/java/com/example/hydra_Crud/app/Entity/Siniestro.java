package com.example.hydra_Crud.app.Entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "siniestro")
public class Siniestro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_siniestro")
    private Integer idSiniestro;

    @Column(name = "suscripcion_id", nullable = false)
    private Integer suscripcionId;

    @Column(name = "paciente_run_p", length = 1000, nullable = false)
    private String pacienteRunP;

    @Column(name = "tipo", length = 20, nullable = false)
    private String tipo;

    @Column(name = "descripcion", nullable = false, columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "observaciones", columnDefinition = "TEXT")
    private String observaciones;

    @Column(name = "estado", length = 20, nullable = false)
    private String estado = "INGRESADO";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "imagenes", columnDefinition = "jsonb")
    private List<String> imagenes;

    @Column(name = "monto_estimado_clp")
    private Integer montoEstimadoClp;

    @Column(name = "monto_estimado_usd")
    private BigDecimal montoEstimadoUsd;

    @Column(name = "deducible_clp")
    private Integer deducibleClp;

    @Column(name = "deducible_usd")
    private BigDecimal deducibleUsd;

    @Column(name = "resuelto_por", length = 1000)
    private String resueltoPor;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "resuelto_en")
    private LocalDateTime resueltoEn;

    @PrePersist
    public void prePersist() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
        if (estado == null) {
            estado = "INGRESADO";
        }
    }

    public Integer getIdSiniestro() { return idSiniestro; }
    public void setIdSiniestro(Integer idSiniestro) { this.idSiniestro = idSiniestro; }

    public Integer getSuscripcionId() { return suscripcionId; }
    public void setSuscripcionId(Integer suscripcionId) { this.suscripcionId = suscripcionId; }

    public String getPacienteRunP() { return pacienteRunP; }
    public void setPacienteRunP(String pacienteRunP) {
        this.pacienteRunP = pacienteRunP != null ? pacienteRunP.toLowerCase().trim() : null;
    }

    public String getTipo() { return tipo; }
    public void setTipo(String tipo) {
        this.tipo = tipo != null ? tipo.trim().toUpperCase() : null;
    }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }

    public String getEstado() { return estado; }
    public void setEstado(String estado) {
        this.estado = estado != null ? estado.trim().toUpperCase() : null;
    }

    public List<String> getImagenes() { return imagenes; }
    public void setImagenes(List<String> imagenes) { this.imagenes = imagenes; }

    public Integer getMontoEstimadoClp() { return montoEstimadoClp; }
    public void setMontoEstimadoClp(Integer montoEstimadoClp) { this.montoEstimadoClp = montoEstimadoClp; }

    public BigDecimal getMontoEstimadoUsd() { return montoEstimadoUsd; }
    public void setMontoEstimadoUsd(BigDecimal montoEstimadoUsd) { this.montoEstimadoUsd = montoEstimadoUsd; }

    public Integer getDeducibleClp() { return deducibleClp; }
    public void setDeducibleClp(Integer deducibleClp) { this.deducibleClp = deducibleClp; }

    public BigDecimal getDeducibleUsd() { return deducibleUsd; }
    public void setDeducibleUsd(BigDecimal deducibleUsd) { this.deducibleUsd = deducibleUsd; }

    public String getResueltoPor() { return resueltoPor; }
    public void setResueltoPor(String resueltoPor) { this.resueltoPor = resueltoPor; }

    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }

    public LocalDateTime getResueltoEn() { return resueltoEn; }
    public void setResueltoEn(LocalDateTime resueltoEn) { this.resueltoEn = resueltoEn; }
}
