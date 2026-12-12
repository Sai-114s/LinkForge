package com.linkforge.config;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI / Swagger configuration for the LinkForge API documentation.
 */
@Configuration
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT"
)
public class OpenApiConfig {

    private final LinkForgeProperties properties;

    public OpenApiConfig(LinkForgeProperties properties) {
        this.properties = properties;
    }

    @Bean
    public OpenAPI linkForgeOpenAPI() {
        String serverUrl = normalizeBaseUrl(properties.baseUrl());
        return new OpenAPI()
                .servers(List.of(new Server()
                        .url(serverUrl)
                        .description("LinkForge API Server")))
                .info(new Info()
                        .title("LinkForge API")
                        .version("v1")
                        .description("REST API for the LinkForge URL shortening and analytics platform.")
                        .contact(new Contact()
                                .name("LinkForge Engineering")
                                .email("engineering@linkforge.local"))
                        .license(new License()
                                .name("Apache 2.0")
                                .url("https://www.apache.org/licenses/LICENSE-2.0")));
    }

    private String normalizeBaseUrl(String baseUrl) {
        String normalized = baseUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
