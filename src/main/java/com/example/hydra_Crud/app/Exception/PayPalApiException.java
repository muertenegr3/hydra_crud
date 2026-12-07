package com.example.hydra_Crud.app.Exception;

/**
 * Error al comunicarse con la API de PayPal.
 * El detalle tecnico se registra en el servidor; al cliente se le entrega
 * un mensaje generico para no filtrar informacion sensible.
 */
public class PayPalApiException extends RuntimeException {

    public PayPalApiException(String message) {
        super(message);
    }

    public PayPalApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
