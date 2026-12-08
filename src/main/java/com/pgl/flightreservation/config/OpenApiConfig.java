package com.pgl.flightreservation.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI flightReservationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Flight Reservation System API")
                        .version("v1")
                        .description("REST API for managing flights, passengers and seat reservations. "
                                + "Errors are returned as RFC 7807 ProblemDetail documents."));
    }
}
