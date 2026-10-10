package com.localagent.application.usecase;

import com.localagent.application.dto.SalesSummaryResult;
import com.localagent.application.port.in.GetSalesSummaryUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.SalePersistencePort;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.Sale;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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

        Map<Long, Integer> unitsByProduct = day.stream()
                .collect(Collectors.groupingBy(Sale::productId, Collectors.summingInt(Sale::quantity)));

        // Con empate de unidades gana el producto de menor id: antes dependía del orden interno del HashMap y podía cambiar.
        SalesSummaryResult.BestSellingProduct best = unitsByProduct.entrySet().stream()
                .max(Map.Entry.<Long, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder())))
                .map(this::toBestSelling)
                .orElse(null);

        return new SalesSummaryResult(date, total, currency, day.size(), best);
    }

    /** La consulta del nombre va aquí y no dentro de un lambda: es una lectura de base de datos, no una transformación. */
    private SalesSummaryResult.BestSellingProduct toBestSelling(Map.Entry<Long, Integer> e) {
        String name = products.findById(e.getKey()).map(Product::getName).orElse("desconocido");
        return new SalesSummaryResult.BestSellingProduct(e.getKey(), name, e.getValue());
    }
}
