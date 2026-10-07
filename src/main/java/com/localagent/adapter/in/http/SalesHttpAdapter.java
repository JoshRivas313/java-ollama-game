package com.localagent.adapter.in.http;

import com.localagent.adapter.in.http.dto.response.SalesSummaryResponse;
import com.localagent.application.dto.SalesSummaryResult;
import com.localagent.application.port.in.GetSalesSummaryUseCase;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/sales")
public class SalesHttpAdapter {

    private final GetSalesSummaryUseCase getSalesSummary;

    public SalesHttpAdapter(GetSalesSummaryUseCase getSalesSummary) {
        this.getSalesSummary = getSalesSummary;
    }

    @Operation(summary = "Resumen de ventas de un día (?date=yyyy-MM-dd)")
    @GetMapping("/summary")
    public SalesSummaryResponse summary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return SalesSummaryResponse.from(getSalesSummary.getSummary(date));
    }
}
