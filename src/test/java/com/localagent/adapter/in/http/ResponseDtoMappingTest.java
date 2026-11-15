package com.localagent.adapter.in.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.localagent.agent.controller.dto.EvaluationReportResponse;
import com.localagent.agent.service.EvaluationReport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El contrato público se arma con DTOs propios, no con los tipos internos de la capa de aplicación. */
class ResponseDtoMappingTest {

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void informeDeEvaluacionConservaCasosYResumenPorModelo() {
        EvaluationReport report = new EvaluationReport(
                List.of(new EvaluationReport.CaseResult("gemma4:e4b", "caso", "pregunta", List.of("a"), List.of("a"), true,
                        "CORRECT", 1200, "ok", null)),
                Map.of("gemma4:e4b", new EvaluationReport.ModelSummary(1, 1, 1.0, 1200, 1200)));

        EvaluationReportResponse r = EvaluationReportResponse.from(report);

        assertEquals("CORRECT", r.results().get(0).verdict());
        assertEquals(1.0, r.byModel().get("gemma4:e4b").accuracy());
        assertEquals(1200, r.byModel().get("gemma4:e4b").avgTimeMs());
    }
}
