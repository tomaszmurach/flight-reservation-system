package com.pgl.flightreservation.config;

import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;

/**
 * Keeps all API messages (including Bean Validation messages) in English, regardless of the
 * {@code Accept-Language} header sent by the client.
 */
@Configuration
public class LocaleConfig {

    /**
     * The bean name {@code localeResolver} is required for the DispatcherServlet to pick it up
     * instead of the auto-configured default.
     */
    @Bean
    public LocaleResolver localeResolver() {
        return new FixedLocaleResolver(Locale.ENGLISH);
    }
}
