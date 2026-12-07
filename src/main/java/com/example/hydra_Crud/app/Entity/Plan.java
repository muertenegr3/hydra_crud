package com.example.hydra_Crud.app.Entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "plan")
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_plan")
    private Integer idPlan;

    @Column(name = "codigo", length = 40, nullable = false, unique = true)
    private String codigo;

    @Column(name = "nombre", length = 120, nullable = false)
    private String nombre;

    @Column(name = "descripcion", columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "precio_usd_mensual", nullable = false)
    private BigDecimal precioUsdMensual;

    @Column(name = "precio_usd_anual", nullable = false)
    private BigDecimal precioUsdAnual;

    @Column(name = "precio_clp_mensual", nullable = false)
    private Integer precioClpMensual;

    @Column(name = "precio_clp_anual", nullable = false)
    private Integer precioClpAnual;

    @Column(name = "paypal_product_id", length = 100)
    private String paypalProductId;

    @Column(name = "paypal_plan_mensual_id", length = 100)
    private String paypalPlanMensualId;

    @Column(name = "paypal_plan_anual_id", length = 100)
    private String paypalPlanAnualId;

    @Column(name = "activo", nullable = false)
    private Boolean activo = true;

    @Column(name = "orden", nullable = false)
    private Integer orden = 0;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @PrePersist
    public void prePersist() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
        if (activo == null) {
            activo = true;
        }
        if (orden == null) {
            orden = 0;
        }
    }

    public Integer getIdPlan() { return idPlan; }
    public void setIdPlan(Integer idPlan) { this.idPlan = idPlan; }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) {
        this.codigo = codigo != null ? codigo.trim().toUpperCase() : null;
    }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) {
        this.nombre = nombre != null ? nombre.trim() : null;
    }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public BigDecimal getPrecioUsdMensual() { return precioUsdMensual; }
    public void setPrecioUsdMensual(BigDecimal precioUsdMensual) { this.precioUsdMensual = precioUsdMensual; }

    public BigDecimal getPrecioUsdAnual() { return precioUsdAnual; }
    public void setPrecioUsdAnual(BigDecimal precioUsdAnual) { this.precioUsdAnual = precioUsdAnual; }

    public Integer getPrecioClpMensual() { return precioClpMensual; }
    public void setPrecioClpMensual(Integer precioClpMensual) { this.precioClpMensual = precioClpMensual; }

    public Integer getPrecioClpAnual() { return precioClpAnual; }
    public void setPrecioClpAnual(Integer precioClpAnual) { this.precioClpAnual = precioClpAnual; }

    public String getPaypalProductId() { return paypalProductId; }
    public void setPaypalProductId(String paypalProductId) { this.paypalProductId = paypalProductId; }

    public String getPaypalPlanMensualId() { return paypalPlanMensualId; }
    public void setPaypalPlanMensualId(String paypalPlanMensualId) { this.paypalPlanMensualId = paypalPlanMensualId; }

    public String getPaypalPlanAnualId() { return paypalPlanAnualId; }
    public void setPaypalPlanAnualId(String paypalPlanAnualId) { this.paypalPlanAnualId = paypalPlanAnualId; }

    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }

    public Integer getOrden() { return orden; }
    public void setOrden(Integer orden) { this.orden = orden; }

    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }
}
