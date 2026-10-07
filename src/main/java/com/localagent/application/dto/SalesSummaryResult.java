package com.localagent.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param totalSales importe vendido, en dinero (no son unidades)
 * @param currency   moneda de {@code totalSales} y de los precios, por ejemplo PEN
 */
public record SalesSummaryResult(LocalDate date, BigDecimal totalSales, String currency, int totalOrders,
                                 BestSellingProduct bestSellingProduct) {

    /** @param unitsSold unidades vendidas del producto */
    public record BestSellingProduct(long id, String name, int unitsSold) {
    }
}
