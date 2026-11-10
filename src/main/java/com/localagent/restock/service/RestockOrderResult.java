package com.localagent.restock.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @param skipped productos que se pidieron pero ya alcanzaban su stock objetivo: no entran en la orden y se informan
 *                para que quien la pidió sepa por qué faltan.
 */
public record RestockOrderResult(Long id, String status, LocalDateTime createdAt, List<Item> items,
                                 List<Skipped> skipped) {

    public record Item(long productId, String productName, int currentStock, int requestedQuantity) {
    }

    public record Skipped(long productId, String productName, int currentStock, int targetStock) {
    }

    public RestockOrderResult(Long id, String status, LocalDateTime createdAt, List<Item> items) {
        this(id, status, createdAt, items, List.of());
    }

    public RestockOrderResult withSkipped(List<Skipped> skipped) {
        return new RestockOrderResult(id, status, createdAt, items, List.copyOf(skipped));
    }
}
