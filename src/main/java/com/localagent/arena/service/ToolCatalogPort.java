package com.localagent.arena.service;

import java.util.List;

/** Las herramientas que Gemma puede llamar, para mostrarlas tal cual las recibe el modelo. */
public interface ToolCatalogPort {

    List<ToolInfo> tools();
}
