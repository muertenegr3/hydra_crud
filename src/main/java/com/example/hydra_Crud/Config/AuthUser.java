package com.example.hydra_Crud.Config;

/**
 * Datos del usuario autenticado extraidos del JWT.
 * Se usa como principal en el SecurityContext.
 */
public record AuthUser(String subject, String rol, String run, String nombre) {
}
