package com.gabicake.api.config;

import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS configuravel por ambiente.
 * APP_CORS_ORIGINS: origens permitidas separadas por virgula
 * (ex.: https://gabicake.vercel.app,https://gabicake-front.onrender.com).
 * Sem a variavel, aceita qualquer origem (uso local/desenvolvimento).
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private static final Logger log = LoggerFactory.getLogger(CorsConfig.class);

    private final String[] origens;

    public CorsConfig(@Value("${app.cors.origins:*}") String origens) {
        this.origens = origens.trim().split("\\s*,\\s*");
        if (Arrays.asList(this.origens).contains("*")) {
            log.warn("CORS aceita qualquer origem (APP_CORS_ORIGINS não definida). "
                    + "Em produção, defina APP_CORS_ORIGINS com o endereço real do front.");
        }
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(origens)
                .allowedMethods("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}