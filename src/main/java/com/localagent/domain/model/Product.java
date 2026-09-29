package com.localagent.domain.model;

import com.localagent.domain.exception.InvalidQuantityException;
import com.localagent.domain.exception.InvalidStockException;

import java.math.BigDecimal;

public class Product {

    private final Long id;
    private final String name;
    private int stock;
    private final int minimumStock;
    private final BigDecimal price;

    public Product(Long id, String name, int stock, int minimumStock, BigDecimal price) {
        if (name == null || name.isBlank()) {
            throw new InvalidStockException("El producto necesita un nombre");
        }
        if (stock < 0 || minimumStock < 0) {
            throw new InvalidStockException("El stock y el stock mínimo no pueden ser negativos");
        }
        if (price == null || price.signum() < 0) {
            throw new InvalidStockException("El precio no puede ser negativo");
        }
        this.id = id;
        this.name = name;
        this.stock = stock;
        this.minimumStock = minimumStock;
        this.price = price;
    }

    public boolean isLowStock() {
        return stock < minimumStock;
    }

    public void increaseStock(int quantity) {
        requirePositive(quantity);
        stock += quantity;
    }

    public void decreaseStock(int quantity) {
        requirePositive(quantity);
        if (quantity > stock) {
            throw new InvalidStockException(
                    "Stock insuficiente de '%s': hay %d y se pidieron %d".formatted(name, stock, quantity));
        }
        stock -= quantity;
    }

    /** Unidades que faltan para llegar a {@code targetStock} (0 si ya se alcanzó). */
    public int quantityNeeded(int targetStock) {
        return Math.max(0, targetStock - stock);
    }

    private static void requirePositive(int quantity) {
        if (quantity <= 0) {
            throw new InvalidQuantityException("La cantidad debe ser mayor a cero");
        }
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public int getStock() { return stock; }
    public int getMinimumStock() { return minimumStock; }
    public BigDecimal getPrice() { return price; }
}
