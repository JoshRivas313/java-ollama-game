package com.localagent.image.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.image.service.ImageJob;
import com.localagent.image.service.ImageStyle;

import java.util.Optional;

/**
 * Crea dibujos en segundo plano: quien pide recibe un id enseguida y consulta el estado, en lugar de mantener una petición
 * abierta uno o dos minutos (que un proxy, un timeout o un cambio de pestaña pueden cortar).
 */
public interface ImageJobUseCase {

    /** Empieza un dibujo y devuelve su id sin esperar al modelo. */
    String start(String description, AgentOptions options);

    default String start(String description, AgentOptions options, ImageStyle style) {
        return start(description, options);
    }

    Optional<ImageJob> find(String id);

    /**
     * Deja de esperar el dibujo. El modelo no se puede detener a mitad: termina lo que escribía y su resultado se descarta.
     *
     * @return false si el trabajo no existe o ya había terminado
     */
    boolean cancel(String id);
}
