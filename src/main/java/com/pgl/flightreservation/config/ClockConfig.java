package com.pgl.flightreservation.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    public static final ZoneId APP_ZONE = ZoneId.of("Europe/Warsaw");

    @Bean
    public Clock clock() {
        return Clock.system(APP_ZONE);
    }
}
