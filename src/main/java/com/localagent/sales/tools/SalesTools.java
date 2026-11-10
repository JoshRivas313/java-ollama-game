package com.localagent.sales.tools;

import com.localagent.agent.tools.ToolRunner;

import com.localagent.sales.service.GetSalesSummaryUseCase;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@Component
public class SalesTools {

    private final GetSalesSummaryUseCase getSalesSummary;
    private final ToolRunner runner;

    SalesTools(GetSalesSummaryUseCase getSalesSummary, ToolRunner runner) {
        this.getSalesSummary = getSalesSummary;
        this.runner = runner;
    }

    @Tool(description = "Devuelve el resumen de ventas de un día: totalSales es DINERO en la moneda indicada en "
            + "currency (nunca unidades), totalOrders es el número de ventas y bestSellingProduct es el producto más "
            + "vendido con unitsSold en UNIDADES. Úsala para preguntas sobre ventas o producto más vendido.")
    public Object getSalesSummary(
            @ToolParam(description = "Fecha en formato ISO yyyy-MM-dd, por ejemplo 2026-09-29") String date) {
        return runner.run("getSalesSummary", false, () -> {
            try {
                return getSalesSummary.getSummary(LocalDate.parse(date.trim()));
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Fecha inválida '" + date + "', use el formato yyyy-MM-dd");
            }
        });
    }
}
