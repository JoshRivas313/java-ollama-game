package com.localagent.application.dto;

public record RestockItemCommand(long productId, int quantity) {
}
