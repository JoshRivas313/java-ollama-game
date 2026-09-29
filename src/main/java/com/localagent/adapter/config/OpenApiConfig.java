package com.localagent.adapter.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("Local Agent API")
                .description("Agente de IA local (Gemma + Ollama + Spring AI) para inventario y ventas")
                .version("0.1.0"));
    }
}
