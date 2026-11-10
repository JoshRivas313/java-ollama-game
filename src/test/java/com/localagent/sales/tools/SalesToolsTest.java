package com.localagent.sales.tools;

import com.localagent.agent.service.AgentTrace;
import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.tools.ToolRunner;
import com.localagent.sales.service.GetSalesSummaryUseCase;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** La fecha es opcional: un modelo pequeño no debe negarse a consultar «hoy» por no saber qué día es. */
class SalesToolsTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-10T15:00:00Z"), ZoneOffset.UTC);

    private final List<LocalDate> asked = new ArrayList<>();
    private final AgentTracePort trace = new AgentTracePort() {
        public void begin() { }
        public void toolExecuted(String tool, Object result, boolean write) { }
        public void toolFailed(String tool, String error, boolean write) { }
        public AgentTrace end() { return null; }
    };
    private final GetSalesSummaryUseCase useCase = date -> { asked.add(date); return null; };
    private final SalesTools tools = new SalesTools(useCase, new ToolRunner(trace), CLOCK);

    @Test
    void sinFechaOConFechaEnBlancoConsultaHoy() {
        tools.getSalesSummary(null);
        tools.getSalesSummary("  ");
        assertEquals(List.of(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10)), asked);
    }

    @Test
    void conFechaConsultaEsaFecha() {
        tools.getSalesSummary(" 2026-11-09 ");
        assertEquals(List.of(LocalDate.of(2026, 11, 9)), asked);
    }

    @Test
    void unaFechaInvalidaDevuelveElErrorAlModeloEnLugarDeRomper() {
        Object result = tools.getSalesSummary("ayer");
        assertEquals(Map.of("error", "Fecha inválida 'ayer', use el formato yyyy-MM-dd"), result);
        assertEquals(List.of(), asked);
    }
}
