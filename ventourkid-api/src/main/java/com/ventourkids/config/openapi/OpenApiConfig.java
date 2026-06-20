package com.ventourkids.config.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration class for OpenAPI documentation.
 */
@Configuration
public class OpenApiConfig {
        /**
         * Creates an OpenAPI bean with the specified information and security scheme.
         *
         * @return the OpenAPI instance
         */
        @Bean
        public OpenAPI ventourKidsOpenAPI() {
                return new OpenAPI()
                                .info(new Info()
                                                .title("VentourKids API")
                                                .version("v1")
                                                .description("VentourKids backend API"))
                                .components(new Components()
                                                .addSecuritySchemes("bearerAuth",
                                                                new SecurityScheme()
                                                                                .type(SecurityScheme.Type.HTTP)
                                                                                .scheme("bearer")
                                                                                .bearerFormat("JWT")));
        }
}
