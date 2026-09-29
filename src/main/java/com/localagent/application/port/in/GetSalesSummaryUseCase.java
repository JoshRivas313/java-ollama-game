package com.localagent.application.port.in;

import com.localagent.application.dto.SalesSummaryResult;

import java.time.LocalDate;

public interface GetSalesSummaryUseCase {

    SalesSummaryResult getSummary(LocalDate date);
}
