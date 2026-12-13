package com.nextloop.ospital.platform.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Adds the bearer token to Swagger UI: log in, copy {@code access_token}, press Authorize. */
@Configuration
class OpenApiConfig {
  @Bean
  OpenAPI ospitalOpenApi() {
    return new OpenAPI()
        .info(new Info().title("OSpital API").version("v1"))
        .components(
            new Components()
                .addSecuritySchemes(
                    "access_token",
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
        .addSecurityItem(new SecurityRequirement().addList("access_token"));
  }
}
