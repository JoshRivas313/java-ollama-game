package com.localagent.sales.service;


import java.time.LocalDate;

public interface GetSalesSummaryUseCase {

    SalesSummaryResult getSummary(LocalDate date);
}
