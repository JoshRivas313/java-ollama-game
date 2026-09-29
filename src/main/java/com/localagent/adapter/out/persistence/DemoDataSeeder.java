package com.localagent.adapter.out.persistence;

import com.localagent.adapter.out.persistence.product.ProductJpaRepository;
import com.localagent.adapter.out.persistence.product.entity.ProductEntity;
import com.localagent.adapter.out.persistence.sale.SaleJpaRepository;
import com.localagent.adapter.out.persistence.sale.entity.SaleEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** Carga datos de demostración la primera vez que se crea la base SQLite. */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final ProductJpaRepository products;
    private final SaleJpaRepository sales;
    private final Clock clock;

    public DemoDataSeeder(ProductJpaRepository products, SaleJpaRepository sales, Clock clock) {
        this.products = products;
        this.sales = sales;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (products.count() > 0) {
            return;
        }
        List<ProductEntity> saved = products.saveAll(List.of(
                new ProductEntity(null, "Laptop Lenovo", 12, 5, new BigDecimal("3200.00")),
                new ProductEntity(null, "Teclado Logitech", 3, 10, new BigDecimal("180.00")),
                new ProductEntity(null, "Mouse MX Master", 2, 8, new BigDecimal("450.00")),
                new ProductEntity(null, "Monitor Dell 24", 15, 6, new BigDecimal("700.00")),
                new ProductEntity(null, "Mouse Logitech", 20, 10, new BigDecimal("60.00")),
                new ProductEntity(null, "Webcam HD", 4, 6, new BigDecimal("120.00")),
                new ProductEntity(null, "Auriculares Sony", 9, 5, new BigDecimal("250.00"))));

        LocalDate today = LocalDate.now(clock);
        for (LocalDate day : List.of(today, today.minusDays(1))) {
            sales.saveAll(List.of(
                    sale(saved.get(4), 12, day),
                    sale(saved.get(4), 22, day),
                    sale(saved.get(1), 5, day),
                    sale(saved.get(0), 2, day),
                    sale(saved.get(6), 3, day)));
        }
        log.info("Datos de demostración cargados: {} productos", saved.size());
    }

    private static SaleEntity sale(ProductEntity p, int quantity, LocalDate date) {
        return new SaleEntity(null, p.getId(), quantity, p.getPrice().multiply(BigDecimal.valueOf(quantity)), date);
    }
}
