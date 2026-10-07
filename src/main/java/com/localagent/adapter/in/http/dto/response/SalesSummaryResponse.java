package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.SalesSummaryResult;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SalesSummaryResponse(
        LocalDate date,
        @Schema(description = "Importe vendido, en dinero (no son unidades)") BigDecimal totalSales,
        @Schema(description = "Moneda de totalSales, por ejemplo PEN") String currency,
        @Schema(description = "Número de ventas del día") int totalOrders,
        BestSellingProduct bestSellingProduct) {

    public record BestSellingProduct(long id, String name,
                                     @Schema(description = "Unidades vendidas") int unitsSold) {
    }

    public static SalesSummaryResponse from(SalesSummaryResult r) {
        SalesSummaryResult.BestSellingProduct b = r.bestSellingProduct();
        return new SalesSummaryResponse(r.date(), r.totalSales(), r.currency(), r.totalOrders(),
                b == null ? null : new BestSellingProduct(b.id(), b.name(), b.unitsSold()));
    }
}
