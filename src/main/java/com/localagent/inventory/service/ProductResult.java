package com.localagent.inventory.service;

import java.math.BigDecimal;

public record ProductResult(Long id, String name, int stock, int minimumStock, BigDecimal price, boolean lowStock) {
}
