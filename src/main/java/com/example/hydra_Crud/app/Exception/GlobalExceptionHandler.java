package com.example.hydra_Crud.app.Exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> manejarApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus()).body(cuerpo(ex.getMessage()));
    }

    @ExceptionHandler(PayPalApiException.class)
    public ResponseEntity<Map<String, Object>> manejarPayPal(PayPalApiException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(cuerpo("No se pudo completar la operacion con PayPal. Intenta nuevamente."));
    }

    @ExceptionHandler(WebpayApiException.class)
    public ResponseEntity<Map<String, Object>> manejarWebpay(WebpayApiException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(cuerpo("No se pudo completar la operacion con Webpay. Intenta nuevamente."));
    }

    private Map<String, Object> cuerpo(String mensaje) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", mensaje);
        body.put("message", mensaje);
        return body;
    }
}
