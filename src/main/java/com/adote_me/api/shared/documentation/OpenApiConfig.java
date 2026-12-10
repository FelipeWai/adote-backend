package com.adote_me.api.shared.documentation;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    @Bean
    OpenAPI adoteOpenApi() {
        return new OpenAPI().info(new Info()
                .title("AdotE API")
                .description("API da plataforma AdotE de adoção de animais.")
                .version("0.0.1-SNAPSHOT"));
    }
}
