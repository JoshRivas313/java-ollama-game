package com.localagent.restock.service;

public record RestockItemCommand(long productId, int quantity) {
}
