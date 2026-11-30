package com.example.hydra_Crud.app.Entity;

import jakarta.persistence.*;

@Entity
@Table(name = "solicitud")
public class Solicitud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_solicitud")
    private Integer idSolicitud;

    @Column(name = "descripcion", length = 100)
    private String descripcion;

    @Column(name = "empleados_run", length = 1000)
    private String empleadosRun;

    @Column(name = "paciente_run_p", length = 1000)
    private String pacienteRunP;

    @Column(name = "clinica_id_clinica")
    private Integer clinicaIdClinica;

    @Column(name = "empleados_rol_rol_id_rol")
    private Integer empleadosRolRolIdRol;

    @Column(name = "empleados_rol_empleados_run", length = 1000)
    private String empleadosRolEmpleadosRun;

    @Column(name = "empleados_run2", length = 1000)
    private String empleadosRun2;

    @Column(name = "stock_protesis_id_item")
    private Integer stockProtesisIdItem;

    public Integer getIdSolicitud() { return idSolicitud; }
    public void setIdSolicitud(Integer idSolicitud) { this.idSolicitud = idSolicitud; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion != null ? descripcion.trim() : null;
    }

    public String getEmpleadosRun() { return empleadosRun; }
    public void setEmpleadosRun(String empleadosRun) {
        this.empleadosRun = empleadosRun != null ? empleadosRun.toLowerCase().trim() : null;
    }

    public String getPacienteRunP() { return pacienteRunP; }
    public void setPacienteRunP(String pacienteRunP) {
        this.pacienteRunP = pacienteRunP != null ? pacienteRunP.toLowerCase().trim() : null;
    }

    public Integer getClinicaIdClinica() { return clinicaIdClinica; }
    public void setClinicaIdClinica(Integer clinicaIdClinica) {
        this.clinicaIdClinica = clinicaIdClinica;
    }

    public Integer getEmpleadosRolRolIdRol() { return empleadosRolRolIdRol; }
    public void setEmpleadosRolRolIdRol(Integer empleadosRolRolIdRol) {
        this.empleadosRolRolIdRol = empleadosRolRolIdRol;
    }

    public String getEmpleadosRolEmpleadosRun() { return empleadosRolEmpleadosRun; }
    public void setEmpleadosRolEmpleadosRun(String empleadosRolEmpleadosRun) {
        this.empleadosRolEmpleadosRun = empleadosRolEmpleadosRun != null
            ? empleadosRolEmpleadosRun.toLowerCase().trim() : null;
    }

    public String getEmpleadosRun2() { return empleadosRun2; }
    public void setEmpleadosRun2(String empleadosRun2) {
        this.empleadosRun2 = empleadosRun2 != null ? empleadosRun2.toLowerCase().trim() : null;
    }

    public Integer getStockProtesisIdItem() { return stockProtesisIdItem; }
    public void setStockProtesisIdItem(Integer stockProtesisIdItem) {
        this.stockProtesisIdItem = stockProtesisIdItem;
    }
}
