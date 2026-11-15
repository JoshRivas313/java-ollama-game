package com.localagent.agent.service;

import java.util.List;

/** Lo que entró y salió del modelo en una consulta: el prompt de sistema, el del usuario, las herramientas llamadas y la respuesta. */
public record AgentDebug(String systemPrompt, String userPrompt, List<ToolDetail> toolCalls, String finalText) {
}
