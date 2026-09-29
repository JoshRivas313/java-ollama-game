package com.localagent.domain;

import com.localagent.domain.exception.InvalidQuantityException;
import com.localagent.domain.exception.InvalidStockException;
import com.localagent.domain.model.Product;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductTest {

    private Product product(int stock, int min) {
        return new Product(1L, "Teclado", stock, min, new BigDecimal("10"));
    }

    @Test
    void lowStockOnlyWhenStrictlyBelowMinimum() {
        assertTrue(product(3, 10).isLowStock());
        assertFalse(product(10, 10).isLowStock());
    }

    @Test
    void quantityNeededNeverNegative() {
        assertEquals(17, product(3, 10).quantityNeeded(20));
        assertEquals(0, product(25, 10).quantityNeeded(20));
    }

    @Test
    void decreaseBeyondStockFails() {
        assertThrows(InvalidStockException.class, () -> product(3, 10).decreaseStock(4));
    }

    @Test
    void increaseRejectsNonPositive() {
        assertThrows(InvalidQuantityException.class, () -> product(3, 10).increaseStock(0));
    }
}
