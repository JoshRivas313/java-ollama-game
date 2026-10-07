package com.localagent.application;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.dto.SalesSummaryResult;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.SalePersistencePort;
import com.localagent.application.usecase.GetSalesSummaryUseCaseImpl;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.Sale;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GetSalesSummaryUseCaseTest {

    private static final LocalDate DAY = LocalDate.of(2026, 10, 5);

    private static ProductPersistencePort products() {
        List<Product> all = List.of(new Product(5L, "Mouse Logitech", 20, 10, new BigDecimal("60")),
                new Product(2L, "Teclado Logitech", 3, 10, new BigDecimal("180")));
        return new ProductPersistencePort() {
            public Optional<Product> findById(long id) { return all.stream().filter(p -> p.getId() == id).findFirst(); }
            public List<Product> searchByName(String name) { return List.of(); }
            public PageResult<Product> findPage(PageQuery q) { return new PageResult<>(all, 0, 10, all.size()); }
            public List<Product> findAllById(Collection<Long> ids) { return all; }
            public List<Product> findLowStock() { return List.of(); }
            public Product save(Product product) { return product; }
        };
    }

    private static SalePersistencePort sales(List<Sale> day) {
        return date -> date.equals(DAY) ? day : List.of();
    }

    @Test
    void sumaElImporteContabilizaLasVentasEIndicaLaMoneda() {
        List<Sale> day = List.of(new Sale(1L, 5, 12, new BigDecimal("720"), DAY), new Sale(2L, 5, 22, new BigDecimal("1320"), DAY),
                new Sale(3L, 2, 5, new BigDecimal("900"), DAY));

        SalesSummaryResult r = new GetSalesSummaryUseCaseImpl(sales(day), products(), "PEN").getSummary(DAY);

        assertEquals(new BigDecimal("2940"), r.totalSales());   // dinero, no unidades
        assertEquals("PEN", r.currency());
        assertEquals(3, r.totalOrders());
        assertEquals("Mouse Logitech", r.bestSellingProduct().name());
        assertEquals(34, r.bestSellingProduct().unitsSold());    // 12 + 22 unidades
    }

    @Test
    void unDiaSinVentasDevuelveCerosYSinProductoMasVendido() {
        SalesSummaryResult r = new GetSalesSummaryUseCaseImpl(sales(List.of()), products(), "USD")
                .getSummary(LocalDate.of(2020, 1, 1));
        assertEquals(BigDecimal.ZERO, r.totalSales());
        assertEquals(0, r.totalOrders());
        assertEquals("USD", r.currency());
        assertNull(r.bestSellingProduct());
    }
}
