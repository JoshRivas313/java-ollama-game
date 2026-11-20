package com.localagent.arena.tools.impl;

import com.localagent.arena.service.ToolCatalogPort;
import com.localagent.arena.dto.ToolInfo;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import com.localagent.arena.tools.ArenaTools;

/** El catálogo sale de las MISMAS anotaciones @Tool que lee el modelo: lo que se muestra es exactamente lo que recibe. */
@Component
public class ToolCatalogPortImpl implements ToolCatalogPort {

    private static final Set<String> WRITES = Set.of("attack", "heal", "guard", "useItem");

    private final List<ToolInfo> tools;

    public ToolCatalogPortImpl(ArenaTools arenaTools) {
        this.tools = Arrays.stream(ToolCallbacks.from(arenaTools)).map(ToolCatalogPortImpl::info).toList();
    }

    private static ToolInfo info(ToolCallback callback) {
        var definition = callback.getToolDefinition();
        return new ToolInfo(definition.name(), definition.description(), definition.inputSchema(), WRITES.contains(definition.name()));
    }

    @Override
    public List<ToolInfo> tools() {
        return tools;
    }
}
