package com.localagent.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("Arena API")
                .description("Batalla por turnos contra Gemma, un modelo local: ella propone la jugada y el servidor decide si es válida.")
                .version("0.1.0"));
    }
}
