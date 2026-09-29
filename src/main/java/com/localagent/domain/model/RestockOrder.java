package com.localagent.domain.model;

import com.localagent.domain.exception.RestockOrderException;
import com.localagent.domain.valueobject.RestockStatus;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RestockOrder {

    private final Long id;
    private final RestockStatus status;
    private final LocalDateTime createdAt;
    private final List<RestockOrderItem> items;

    public RestockOrder(Long id, RestockStatus status, LocalDateTime createdAt, List<RestockOrderItem> items) {
        if (items == null || items.isEmpty()) {
            throw new RestockOrderException("Una orden de reposición necesita al menos un producto");
        }
        Set<Long> seen = new HashSet<>();
        for (RestockOrderItem item : items) {
            if (!seen.add(item.productId())) {
                throw new RestockOrderException("El producto " + item.productId() + " está repetido en la orden");
            }
        }
        this.id = id;
        this.status = status;
        this.createdAt = createdAt;
        this.items = List.copyOf(items);
    }

    public static RestockOrder create(List<RestockOrderItem> items, LocalDateTime now) {
        return new RestockOrder(null, RestockStatus.CREATED, now, items);
    }

    public Long getId() { return id; }
    public RestockStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<RestockOrderItem> getItems() { return items; }
}
