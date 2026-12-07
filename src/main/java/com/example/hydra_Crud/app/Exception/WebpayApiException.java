package com.example.hydra_Crud.app.Exception;

public class WebpayApiException extends RuntimeException {

    public WebpayApiException(String message) {
        super(message);
    }

    public WebpayApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
