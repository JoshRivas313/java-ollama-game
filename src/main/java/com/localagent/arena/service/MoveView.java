package com.localagent.arena.service;

/** Una jugada tal como se ofrece a quien juega: qué hace, cuánto cuesta y si se puede usar ahora. */
public record MoveView(String key, String label, String effect, int energyCost, boolean usable, String reason) {
}
