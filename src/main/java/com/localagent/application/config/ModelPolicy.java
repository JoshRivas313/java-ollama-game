package com.localagent.application.config;

import com.localagent.application.exception.ModelNotAllowedException;

import java.util.Set;

/**
 * Modelos que el cliente puede elegir por consulta. Sin esto, cualquiera que llame a la API podría pedir un modelo
 * de decenas de GB y agotar la memoria y la CPU de la máquina que ejecuta el agente.
 *
 * @param allowed nombres exactos permitidos (el modelo por defecto debe incluirse al construir la política)
 */
public record ModelPolicy(Set<String> allowed) {

    public ModelPolicy {
        allowed = Set.copyOf(allowed);
    }

    /** Un modelo vacío o nulo significa "el configurado por defecto" y siempre se acepta. */
    public void ensureAllowed(String model) {
        if (model == null || model.isBlank()) {
            return;
        }
        if (!allowed.contains(model.trim())) {
            throw new ModelNotAllowedException(model.trim(), allowed);
        }
    }
}
