package com.localagent.arena.dto;

/** Lo que recibe Gemma tras una jugada válida. */
public record ActionResult(String event, int yourHp, int rivalHp, boolean battleOver) {
}
