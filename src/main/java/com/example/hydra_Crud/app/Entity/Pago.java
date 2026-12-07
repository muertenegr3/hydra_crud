package com.example.hydra_Crud.app.Entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "pago")
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Integer idPago;

    @Column(name = "monto", nullable = false)
    private BigDecimal monto;

    @Column(name = "fecha", nullable = false)
    private LocalDate fecha;

    @Column(name = "paciente_run_p", length = 1000, nullable = false)
    private String pacienteRunP;

    @Column(name = "metodo_pago_id_metodo", nullable = false)
    private Integer metodoPagoIdMetodo;

    @Column(name = "estado_pago_id_estado", nullable = false)
    private Integer estadoPagoIdEstado;

    @Column(name = "moneda", length = 3, nullable = false)
    private String moneda = "CLP";

    @Column(name = "gateway", length = 20)
    private String gateway;

    @Column(name = "tipo", length = 20, nullable = false)
    private String tipo = "UNICO";

    @Column(name = "suscripcion_id_suscripcion")
    private Integer suscripcionIdSuscripcion;

    @Column(name = "paypal_order_id", length = 100)
    private String paypalOrderId;

    @Column(name = "paypal_capture_id", length = 100)
    private String paypalCaptureId;

    @Column(name = "tbk_buy_order", length = 100)
    private String tbkBuyOrder;

    @Column(name = "tbk_authorization_code", length = 50)
    private String tbkAuthorizationCode;

    @Column(name = "tbk_response_code")
    private Integer tbkResponseCode;

    @Column(name = "referencia", length = 200)
    private String referencia;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @PrePersist
    public void prePersist() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
        if (moneda == null) {
            moneda = "CLP";
        }
        if (tipo == null) {
            tipo = "UNICO";
        }
    }

    public Integer getIdPago() { return idPago; }
    public void setIdPago(Integer idPago) { this.idPago = idPago; }

    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }

    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }

    public String getPacienteRunP() { return pacienteRunP; }
    public void setPacienteRunP(String pacienteRunP) {
        this.pacienteRunP = pacienteRunP != null ? pacienteRunP.toLowerCase().trim() : null;
    }

    public Integer getMetodoPagoIdMetodo() { return metodoPagoIdMetodo; }
    public void setMetodoPagoIdMetodo(Integer metodoPagoIdMetodo) { this.metodoPagoIdMetodo = metodoPagoIdMetodo; }

    public Integer getEstadoPagoIdEstado() { return estadoPagoIdEstado; }
    public void setEstadoPagoIdEstado(Integer estadoPagoIdEstado) { this.estadoPagoIdEstado = estadoPagoIdEstado; }

    public String getMoneda() { return moneda; }
    public void setMoneda(String moneda) {
        this.moneda = moneda != null ? moneda.trim().toUpperCase() : null;
    }

    public String getGateway() { return gateway; }
    public void setGateway(String gateway) {
        this.gateway = gateway != null ? gateway.trim().toUpperCase() : null;
    }

    public String getTipo() { return tipo; }
    public void setTipo(String tipo) {
        this.tipo = tipo != null ? tipo.trim().toUpperCase() : null;
    }

    public Integer getSuscripcionIdSuscripcion() { return suscripcionIdSuscripcion; }
    public void setSuscripcionIdSuscripcion(Integer suscripcionIdSuscripcion) {
        this.suscripcionIdSuscripcion = suscripcionIdSuscripcion;
    }

    public String getPaypalOrderId() { return paypalOrderId; }
    public void setPaypalOrderId(String paypalOrderId) { this.paypalOrderId = paypalOrderId; }

    public String getPaypalCaptureId() { return paypalCaptureId; }
    public void setPaypalCaptureId(String paypalCaptureId) { this.paypalCaptureId = paypalCaptureId; }

    public String getTbkBuyOrder() { return tbkBuyOrder; }
    public void setTbkBuyOrder(String tbkBuyOrder) { this.tbkBuyOrder = tbkBuyOrder; }

    public String getTbkAuthorizationCode() { return tbkAuthorizationCode; }
    public void setTbkAuthorizationCode(String tbkAuthorizationCode) { this.tbkAuthorizationCode = tbkAuthorizationCode; }

    public Integer getTbkResponseCode() { return tbkResponseCode; }
    public void setTbkResponseCode(Integer tbkResponseCode) { this.tbkResponseCode = tbkResponseCode; }

    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }

    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }
}
