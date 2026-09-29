package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.RestockOrderResult;

import java.time.LocalDateTime;
import java.util.List;

public record RestockOrderResponse(Long id, String status, LocalDateTime createdAt, List<Item> items) {

    public record Item(long productId, String productName, int quantity) {
    }

    public static RestockOrderResponse from(RestockOrderResult r) {
        return new RestockOrderResponse(r.id(), r.status(), r.createdAt(),
                r.items().stream().map(i -> new Item(i.productId(), i.productName(), i.requestedQuantity()))
                        .toList());
    }
}
