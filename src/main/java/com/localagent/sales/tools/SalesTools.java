package com.localagent.sales.tools;

import com.localagent.agent.tools.ToolRunner;

import com.localagent.sales.service.GetSalesSummaryUseCase;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@Component
public class SalesTools {

    private final GetSalesSummaryUseCase getSalesSummary;
    private final ToolRunner runner;
    private final Clock clock;

    SalesTools(GetSalesSummaryUseCase getSalesSummary, ToolRunner runner, Clock clock) {
        this.getSalesSummary = getSalesSummary;
        this.runner = runner;
        this.clock = clock;
    }

    @Tool(description = "Devuelve el resumen de ventas de un día: totalSales es DINERO en la moneda indicada en "
            + "currency (nunca unidades), totalOrders es el número de ventas y bestSellingProduct es el producto más "
            + "vendido con unitsSold en UNIDADES. Úsala para preguntas sobre ventas o producto más vendido. Para HOY no hace " +
            "falta indicar la fecha.")
    public Object getSalesSummary(
            @ToolParam(required = false, description = "Fecha en formato ISO yyyy-MM-dd, por ejemplo 2026-09-29. "
                    + "Si se omite se usa la fecha de hoy.") String date) {
        return runner.run("getSalesSummary", false, () -> {
            try {
                // Un modelo pequeño a veces se niega a consultar «hoy» por no saber la fecha: sin fecha, la pone el servidor.
                return getSalesSummary.getSummary(date == null || date.isBlank()
                        ? LocalDate.now(clock) : LocalDate.parse(date.trim()));
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Fecha inválida '" + date + "', use el formato yyyy-MM-dd");
            }
        });
    }
}
