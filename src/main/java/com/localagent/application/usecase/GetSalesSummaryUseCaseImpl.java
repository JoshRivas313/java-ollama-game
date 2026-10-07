package com.localagent.application.usecase;

import com.localagent.application.dto.SalesSummaryResult;
import com.localagent.application.port.in.GetSalesSummaryUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.SalePersistencePort;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.Sale;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GetSalesSummaryUseCaseImpl implements GetSalesSummaryUseCase {

    private final SalePersistencePort sales;
    private final ProductPersistencePort products;
    private final String currency;

    public GetSalesSummaryUseCaseImpl(SalePersistencePort sales, ProductPersistencePort products, String currency) {
        this.sales = sales;
        this.products = products;
        this.currency = currency;
    }

    @Override
    public SalesSummaryResult getSummary(LocalDate date) {
        List<Sale> day = sales.findByDate(date);
        BigDecimal total = day.stream().map(Sale::total).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<Long, Integer> unitsByProduct = new HashMap<>();
        day.forEach(s -> unitsByProduct.merge(s.productId(), s.quantity(), Integer::sum));

        SalesSummaryResult.BestSellingProduct best = unitsByProduct.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(e -> {
                    String name = products.findById(e.getKey()).map(Product::getName).orElse("desconocido");
                    return new SalesSummaryResult.BestSellingProduct(e.getKey(), name, e.getValue());
                })
                .orElse(null);

        return new SalesSummaryResult(date, total, currency, day.size(), best);
    }
}
