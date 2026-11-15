package com.localagent.arena.service;

/** Lo que recibe Gemma tras una jugada válida. */
public record ActionResult(String event, int yourHp, int rivalHp, boolean battleOver) {
}
