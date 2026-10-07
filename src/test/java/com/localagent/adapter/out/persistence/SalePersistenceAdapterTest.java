package com.localagent.adapter.out.persistence;

import com.localagent.adapter.out.persistence.product.ProductJpaRepository;
import com.localagent.adapter.out.persistence.product.entity.ProductEntity;
import com.localagent.adapter.out.persistence.sale.SaleJpaRepository;
import com.localagent.adapter.out.persistence.sale.SalePersistenceAdapter;
import com.localagent.adapter.out.persistence.sale.entity.SaleEntity;
import com.localagent.domain.model.Sale;
import com.localagent.support.SqliteJpaTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SqliteJpaTest
class SalePersistenceAdapterTest {

    private static final LocalDate DAY = LocalDate.of(2026, 10, 5);

    @Autowired SalePersistenceAdapter adapter;
    @Autowired SaleJpaRepository repository;
    @Autowired ProductJpaRepository productRepository;

    /** Las claves foráneas están activas: una venta solo puede apuntar a un producto que existe. */
    private long mouse;
    private long keyboard;

    @BeforeEach
    void productosExistentes() {
        mouse = productRepository.save(new ProductEntity(null, "Mouse Logitech", 20, 10, new BigDecimal("60"))).getId();
        keyboard = productRepository.save(new ProductEntity(null, "Teclado Logitech", 3, 10, new BigDecimal("180"))).getId();
    }

    private void sale(long productId, int quantity, String total, LocalDate date) {
        repository.save(new SaleEntity(null, productId, quantity, new BigDecimal(total), date));
    }

    @Test
    void devuelveSoloLasVentasDeEseDiaConSusDatos() {
        sale(mouse, 12, "720.00", DAY);
        sale(keyboard, 5, "900.00", DAY);
        sale(mouse, 99, "5940.00", DAY.minusDays(1));
        sale(mouse, 1, "60.00", DAY.plusDays(1));

        List<Sale> day = adapter.findByDate(DAY);

        assertEquals(2, day.size());
        assertEquals(17, day.stream().mapToInt(Sale::quantity).sum());
        assertEquals(0, new BigDecimal("1620.00").compareTo(
                day.stream().map(Sale::total).reduce(BigDecimal.ZERO, BigDecimal::add)));
        assertTrue(day.stream().allMatch(s -> s.date().equals(DAY)));
    }

    @Test
    void unDiaSinVentasDevuelveUnaListaVacia() {
        sale(mouse, 1, "60.00", DAY);
        assertTrue(adapter.findByDate(LocalDate.of(2020, 1, 1)).isEmpty());
    }
}
