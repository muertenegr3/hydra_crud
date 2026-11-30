package com.example.hydra_Crud.app.Entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Receta emitida desde el modulo medico.
 *
 * Se guarda en una tabla nueva (recetas_emitidas) para no tocar la tabla
 * historica "recetas", que tiene otra estructura y sigue usandose desde el
 * CRUD generico.
 *
 * Estados:
 *  - PENDIENTE
 *  - APROBADO
 *  - ENTREGADO
 *  - ENTREGADO_INCOMPLETO (motivo_estado obligatorio)
 *  - RECHAZADO (bloquea la visualizacion del QR)
 */
@Entity
@Table(name = "recetas_emitidas")
public class RecetaEmitida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "token", length = 64, nullable = false, unique = true)
    private String token;

    @Column(name = "paciente_run_hash", length = 64, nullable = false)
    private String pacienteRunHash;

    @Column(name = "paciente_nombre", length = 255, nullable = false)
    private String pacienteNombre;

    @Column(name = "medico_nombre", length = 255)
    private String medicoNombre;

    @Column(name = "email_paciente", length = 255)
    private String emailPaciente;

    @Column(name = "medicamentos", nullable = false, columnDefinition = "TEXT")
    private String medicamentos;

    @Column(name = "indicaciones", columnDefinition = "TEXT")
    private String indicaciones;

    @Column(name = "estado", length = 30, nullable = false)
    private String estado;

    @Column(name = "motivo_estado", columnDefinition = "TEXT")
    private String motivoEstado;

    @Column(name = "pdf_key", length = 500)
    private String pdfKey;

    @Column(name = "email_enviado", nullable = false)
    private boolean emailEnviado;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "actualizado_en")
    private LocalDateTime actualizadoEn;

    @Column(name = "entregado_en")
    private LocalDateTime entregadoEn;

    @Column(name = "entregado_por", length = 255)
    private String entregadoPor;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getPacienteRunHash() { return pacienteRunHash; }
    public void setPacienteRunHash(String pacienteRunHash) { this.pacienteRunHash = pacienteRunHash; }

    public String getPacienteNombre() { return pacienteNombre; }
    public void setPacienteNombre(String pacienteNombre) { this.pacienteNombre = pacienteNombre; }

    public String getMedicoNombre() { return medicoNombre; }
    public void setMedicoNombre(String medicoNombre) { this.medicoNombre = medicoNombre; }

    public String getEmailPaciente() { return emailPaciente; }
    public void setEmailPaciente(String emailPaciente) { this.emailPaciente = emailPaciente; }

    public String getMedicamentos() { return medicamentos; }
    public void setMedicamentos(String medicamentos) { this.medicamentos = medicamentos; }

    public String getIndicaciones() { return indicaciones; }
    public void setIndicaciones(String indicaciones) { this.indicaciones = indicaciones; }

    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }

    public String getMotivoEstado() { return motivoEstado; }
    public void setMotivoEstado(String motivoEstado) { this.motivoEstado = motivoEstado; }

    public String getPdfKey() { return pdfKey; }
    public void setPdfKey(String pdfKey) { this.pdfKey = pdfKey; }

    public boolean isEmailEnviado() { return emailEnviado; }
    public void setEmailEnviado(boolean emailEnviado) { this.emailEnviado = emailEnviado; }

    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }

    public LocalDateTime getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(LocalDateTime actualizadoEn) { this.actualizadoEn = actualizadoEn; }

    public LocalDateTime getEntregadoEn() { return entregadoEn; }
    public void setEntregadoEn(LocalDateTime entregadoEn) { this.entregadoEn = entregadoEn; }

    public String getEntregadoPor() { return entregadoPor; }
    public void setEntregadoPor(String entregadoPor) { this.entregadoPor = entregadoPor; }
}
