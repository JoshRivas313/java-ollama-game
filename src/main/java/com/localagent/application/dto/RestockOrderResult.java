package com.localagent.application.dto;

import java.time.LocalDateTime;
import java.util.List;

public record RestockOrderResult(Long id, String status, LocalDateTime createdAt, List<Item> items) {

    public record Item(long productId, String productName, int currentStock, int requestedQuantity) {
    }
}
