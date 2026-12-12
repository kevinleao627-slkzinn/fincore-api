package com.kevin.fincore.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI fincoreOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FinCore API")
                        .version("v1")
                        .description("""
                                Simulação educacional de um backend bancário: \
                                usuários, contas, transferências e extrato.
                                Não movimenta dinheiro real."""))
                .components(new Components().addSecuritySchemes(BEARER,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
