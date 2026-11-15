package com.localagent;

import com.localagent.agent.service.AiModelPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** SWAGGER_ENABLED=false apaga la documentación interactiva (por ejemplo al exponer la aplicación). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=jdbc:sqlite::memory:", "agent.warmup.enabled=false", "springdoc.api-docs.enabled=false",
                "springdoc.swagger-ui.enabled=false"})
class SwaggerToggleTest {

    @Autowired TestRestTemplate http;
    @MockitoBean AiModelPort model;

    @Test
    void conSwaggerApagadoLaDocumentacionNoSeSirveYLaApiSigueFuncionando() {
        assertEquals(HttpStatus.NOT_FOUND, http.getForEntity("/v3/api-docs", String.class).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, http.getForEntity("/swagger-ui/index.html", String.class).getStatusCode());
        assertEquals(HttpStatus.OK, http.getForEntity("/api/arena/scoreboard", String.class).getStatusCode());
    }
}
