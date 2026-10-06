package com.localagent.adapter.in.http.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreateRestockRequest(
        @NotEmpty(message = "items no puede estar vacío") List<@NotNull(message = "cada item es obligatorio") @Valid Item> items) {

    public record Item(@Min(value = 1, message = "productId inválido") long productId,
                       @Min(value = 1, message = "quantity debe ser mayor a 0") int quantity) {
    }
}
