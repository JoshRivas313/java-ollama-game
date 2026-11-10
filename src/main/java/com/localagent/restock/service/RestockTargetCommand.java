package com.localagent.restock.service;

/** Reponer un producto hasta {@code targetStock} unidades; la cantidad a pedir la calcula el servidor. */
public record RestockTargetCommand(long productId, int targetStock) {
}
