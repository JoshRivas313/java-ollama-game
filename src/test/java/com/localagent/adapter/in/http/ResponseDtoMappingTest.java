package com.localagent.adapter.in.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.localagent.adapter.in.http.dto.response.EvaluationReportResponse;
import com.localagent.adapter.in.http.dto.response.ProductResponse;
import com.localagent.adapter.in.http.dto.response.SalesSummaryResponse;
import com.localagent.application.dto.EvaluationReport;
import com.localagent.application.dto.ProductResult;
import com.localagent.application.dto.SalesSummaryResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El contrato público se arma con DTOs propios, no con los tipos internos de la capa de aplicación. */
class ResponseDtoMappingTest {

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void productoConservaTodosLosCampos() throws Exception {
        ProductResponse r = ProductResponse.from(new ProductResult(2L, "Teclado", 3, 10, new BigDecimal("180.00"), true));

        JsonNode node = json.valueToTree(r);
        assertEquals(List.of("id", "name", "stock", "minimumStock", "price", "lowStock"),
                java.util.stream.StreamSupport.stream(java.util.Spliterators.spliteratorUnknownSize(node.fieldNames(), 0), false).toList());
        assertEquals("Teclado", node.get("name").asText());
        assertTrue(node.get("lowStock").asBoolean());
    }

    @Test
    void resumenDeVentasIncluyeMonedaYElProductoMasVendido() {
        SalesSummaryResponse r = SalesSummaryResponse.from(new SalesSummaryResult(LocalDate.of(2026, 10, 5),
                new BigDecimal("10090"), "PEN", 5, new SalesSummaryResult.BestSellingProduct(5, "Mouse Logitech", 34)));

        assertEquals("PEN", r.currency());
        assertEquals(5, r.totalOrders());
        assertEquals("Mouse Logitech", r.bestSellingProduct().name());
        assertEquals(34, r.bestSellingProduct().unitsSold());
    }

    @Test
    void unDiaSinVentasNoTieneProductoMasVendido() {
        SalesSummaryResponse r = SalesSummaryResponse.from(
                new SalesSummaryResult(LocalDate.of(2020, 1, 1), BigDecimal.ZERO, "PEN", 0, null));
        assertNull(r.bestSellingProduct());
    }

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
