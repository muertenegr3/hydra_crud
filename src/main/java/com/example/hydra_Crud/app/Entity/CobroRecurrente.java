package com.example.hydra_Crud.app.Entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "cobro_recurrente")
public class CobroRecurrente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cobro")
    private Integer idCobro;

    @Column(name = "suscripcion_id", nullable = false)
    private Integer suscripcionId;

    @Column(name = "fecha_intento", nullable = false)
    private LocalDateTime fechaIntento;

    @Column(name = "monto_clp", nullable = false)
    private Integer montoClp;

    @Column(name = "buy_order", length = 26, nullable = false, unique = true)
    private String buyOrder;

    @Column(name = "intento", nullable = false)
    private Integer intento = 1;

    @Column(name = "estado", length = 20, nullable = false)
    private String estado;

    @Column(name = "response_code")
    private Integer responseCode;

    @Column(name = "authorization_code", length = 50)
    private String authorizationCode;

    @Column(name = "mensaje", columnDefinition = "TEXT")
    private String mensaje;

    @PrePersist
    public void prePersist() {
        if (fechaIntento == null) {
            fechaIntento = LocalDateTime.now();
        }
        if (intento == null) {
            intento = 1;
        }
    }

    public Integer getIdCobro() { return idCobro; }
    public void setIdCobro(Integer idCobro) { this.idCobro = idCobro; }

    public Integer getSuscripcionId() { return suscripcionId; }
    public void setSuscripcionId(Integer suscripcionId) { this.suscripcionId = suscripcionId; }

    public LocalDateTime getFechaIntento() { return fechaIntento; }
    public void setFechaIntento(LocalDateTime fechaIntento) { this.fechaIntento = fechaIntento; }

    public Integer getMontoClp() { return montoClp; }
    public void setMontoClp(Integer montoClp) { this.montoClp = montoClp; }

    public String getBuyOrder() { return buyOrder; }
    public void setBuyOrder(String buyOrder) { this.buyOrder = buyOrder; }

    public Integer getIntento() { return intento; }
    public void setIntento(Integer intento) { this.intento = intento; }

    public String getEstado() { return estado; }
    public void setEstado(String estado) {
        this.estado = estado != null ? estado.trim().toUpperCase() : null;
    }

    public Integer getResponseCode() { return responseCode; }
    public void setResponseCode(Integer responseCode) { this.responseCode = responseCode; }

    public String getAuthorizationCode() { return authorizationCode; }
    public void setAuthorizationCode(String authorizationCode) { this.authorizationCode = authorizationCode; }

    public String getMensaje() { return mensaje; }
    public void setMensaje(String mensaje) { this.mensaje = mensaje; }
}
