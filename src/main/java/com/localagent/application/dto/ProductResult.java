package com.localagent.application.dto;

import java.math.BigDecimal;

public record ProductResult(Long id, String name, int stock, int minimumStock, BigDecimal price, boolean lowStock) {
}
