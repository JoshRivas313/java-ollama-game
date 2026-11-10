package com.localagent.image.controller.dto;

import com.localagent.agent.controller.dto.AgentResponse;
import com.localagent.common.controller.dto.UsageViews;

import com.localagent.common.service.CostEstimator;
import com.localagent.image.service.CreatedImage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Dibujo vectorial creado por el modelo. El SVG fue reconstruido por el servidor solo con elementos permitidos; "
        + "muéstralo dentro de una etiqueta img, nunca insertado como HTML")
public record ImageResponse(
        @Schema(description = "SVG seguro") String svg,
        String model,
        @Schema(description = "Cuántos elementos o atributos del dibujo original se descartaron por no estar permitidos") int removed,
        long executionTimeMs,
        @Schema(description = "Tokens que consumió el dibujo, medidos por el modelo; null si no los informó")
        AgentResponse.Tokens tokens,
        @Schema(description = "Costo ESTIMADO con las tarifas configuradas (agent.pricing); null si no hay tarifas. Nunca es un cobro real")
        AgentResponse.Cost cost,
        @Schema(description = "Pasos del servidor y lo que tardó cada uno, en orden") List<UsageViews.StageView> stages) {

    public static ImageResponse from(CreatedImage i, CostEstimator costs) {
        return new ImageResponse(i.svg(), i.model(), i.removed(), i.executionTimeMs(), UsageViews.tokens(i.tokens()),
                UsageViews.cost(costs, i.tokens(), i.executionTimeMs()), UsageViews.stages(i.stages()));
    }
}
