package com.localagent.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SalesSummaryResult(LocalDate date, BigDecimal totalSales, int totalOrders,
                                 BestSellingProduct bestSellingProduct) {

    public record BestSellingProduct(long id, String name, int unitsSold) {
    }
}
