package com.example.hydra_Crud.Config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring Boot 4 usa Jackson 3 para la capa web, pero PayPalService y el
 * cliente de PayPal trabajan con arboles JSON de Jackson 2 (el que ya usa
 * jjwt-jackson). Se expone un bean explicito para inyectarlo.
 */
@Configuration
public class JacksonConfig {

    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper();
    }
}
