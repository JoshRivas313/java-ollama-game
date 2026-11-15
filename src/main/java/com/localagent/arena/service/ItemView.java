package com.localagent.arena.service;

/** Un objeto de la mochila tal como se ofrece a quien juega: qué hace, cuántos quedan y si se puede usar ahora. */
public record ItemView(String key, String label, String effect, int count, boolean usable, String reason) {
}
