package com.localagent.adapter.in.http.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Todo es opcional: sin casos se usan los de ejemplo; sin modelos se usa el configurado")
public record EvaluateRequest(
        @Schema(description = "Modelos a comparar", example = "[\"gemma4:e2b\", \"gemma4:e4b\"]", nullable = true)
        List<String> models,
        @Schema(description = "Casos propios; si se omite se usan los casos por defecto", nullable = true)
        List<Case> cases) {

    public record Case(
            @Schema(example = "trampa-sin-tool") String name,
            @Schema(example = "¿Cuál es la capital de Francia?") String prompt,
            @Schema(description = "Tools que debería usar; vacío = ninguna", example = "[]") List<String> expectedTools) {
    }
}
