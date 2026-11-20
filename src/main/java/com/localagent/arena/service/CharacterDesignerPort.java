package com.localagent.arena.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;

import java.util.function.Consumer;
import com.localagent.arena.model.PieceCatalog;

/** Le pide al modelo que diseñe un personaje eligiendo piezas del catálogo, y entrega lo que escribe a medida que lo escribe. */
public interface CharacterDesignerPort {

    /**
     * @param catalog de qué piezas puede elegir (personajes o lugares)
     * @param onText recibe cada trozo de texto en cuanto el modelo lo produce (en el hilo que llama)
     * @return lo que escribió el modelo completo, SIN verificar
     */
    ModelReply design(PieceCatalog catalog, String description, AgentOptions options, Consumer<String> onText);
}
