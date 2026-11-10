package com.localagent.sales.service;

import com.localagent.sales.service.SalesSummaryResult;

import java.time.LocalDate;

public interface GetSalesSummaryUseCase {

    SalesSummaryResult getSummary(LocalDate date);
}
