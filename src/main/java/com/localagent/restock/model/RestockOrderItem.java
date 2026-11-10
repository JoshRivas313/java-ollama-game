package com.localagent.restock.model;

import com.localagent.restock.model.InvalidQuantityException;

public record RestockOrderItem(long productId, int quantity) {

    public RestockOrderItem {
        if (quantity <= 0) {
            throw new InvalidQuantityException(
                    "La cantidad a reponer del producto %d debe ser mayor a cero".formatted(productId));
        }
    }
}
