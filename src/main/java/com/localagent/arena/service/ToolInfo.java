package com.localagent.arena.service;

/** Una herramienta tal como la ve el modelo: su nombre, su descripción y el esquema JSON de sus argumentos. */
public record ToolInfo(String name, String description, String inputSchema, boolean write) {
}
