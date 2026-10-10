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

    private static Sale sale(long id, long productId, int quantity, String total) {
        return new Sale(id, productId, quantity, new BigDecimal(total), DAY);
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

    // Antes dependía del orden interno de un HashMap. Con los ids 1 y 16 ese mapa recorría el 16 primero y, con empate, ganaba: el
    // resultado cambiaba según los ids y no según una regla. Ahora gana siempre el de menor id.
    @Test
    void conEmpateDeUnidadesGanaSiempreElProductoDeMenorIdAunqueElMapaInternoLoRecorraAlReves() {
        List<Product> catalogo = List.of(new Product(1L, "Alfa", 5, 1, new BigDecimal("10")), new Product(16L, "Beta", 5, 1, new BigDecimal("10")));
        ProductPersistencePort productos = new ProductPersistencePort() {
            public Optional<Product> findById(long id) { return catalogo.stream().filter(p -> p.getId() == id).findFirst(); }
            public List<Product> searchByName(String name) { return List.of(); }
            public PageResult<Product> findPage(PageQuery q) { return new PageResult<>(catalogo, 0, 10, catalogo.size()); }
            public List<Product> findAllById(Collection<Long> ids) { return catalogo; }
            public List<Product> findLowStock() { return List.of(); }
            public Product save(Product product) { return product; }
        };
        List<Sale> unoPrimero = List.of(sale(1L, 1, 10, "100"), sale(2L, 16, 10, "100"));
        List<Sale> dieciseisPrimero = List.of(sale(1L, 16, 10, "100"), sale(2L, 1, 10, "100"));

        for (List<Sale> day : List.of(unoPrimero, dieciseisPrimero)) {
            SalesSummaryResult r = new GetSalesSummaryUseCaseImpl(sales(day), productos, "PEN").getSummary(DAY);
            assertEquals("Alfa", r.bestSellingProduct().name(), "el id 1 es menor que el 16, llegue en el orden que llegue");
            assertEquals(10, r.bestSellingProduct().unitsSold());
        }
    }

    @Test
    void variasVentasDelMismoProductoSeSumanAntesDeCompararConLasDeOtro() {
        List<Sale> day = List.of(new Sale(1L, 2, 4, new BigDecimal("720"), DAY), new Sale(2L, 2, 4, new BigDecimal("720"), DAY),
                new Sale(3L, 5, 7, new BigDecimal("420"), DAY));

        SalesSummaryResult r = new GetSalesSummaryUseCaseImpl(sales(day), products(), "PEN").getSummary(DAY);

        assertEquals("Teclado Logitech", r.bestSellingProduct().name(), "4 + 4 = 8 unidades frente a 7");
        assertEquals(8, r.bestSellingProduct().unitsSold());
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
