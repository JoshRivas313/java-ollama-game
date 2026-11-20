package com.localagent.common.service;

import java.util.function.Supplier;

/**
 * Contrato del turno del modelo: una consulta usa el modelo local a la vez. La implementación decide cuántas simultáneas
 * admite y cuánto espera antes de rechazar con {@code ModelBusyException}.
 */
public interface ModelGate {

    /** Ejecuta la acción con un turno; el turno se libera siempre, incluso si la acción falla. */
    <T> T run(Supplier<T> action);
}
