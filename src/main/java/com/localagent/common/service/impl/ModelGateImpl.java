package com.localagent.common.service.impl;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import com.localagent.common.model.ModelBusyException;
import com.localagent.common.service.ModelGate;

/**
 * Limita cuántas consultas usan el modelo local a la vez. Un modelo en una laptop atiende una consulta cada vez: sin
 * este límite, cada petición extra se encola dentro de Ollama sin tope, ocupa un hilo del servidor durante minutos y
 * un cliente puede saturar la máquina. Si no hay turno tras {@code queueWait}, se rechaza en lugar de acumularse.
 */
public final class ModelGateImpl implements ModelGate {

    private final Semaphore permits;
    private final Duration queueWait;

    /**
     * @param maxConcurrent consultas simultáneas permitidas (>= 1)
     * @param queueWait     cuánto espera un turno antes de rechazar (>= 0)
     */
    public ModelGateImpl(int maxConcurrent, Duration queueWait) {
        if (maxConcurrent < 1 || queueWait == null || queueWait.isNegative()) {
            throw new IllegalArgumentException("maxConcurrent debe ser >= 1 y queueWait no puede ser negativo");
        }
        this.permits = new Semaphore(maxConcurrent, true);
        this.queueWait = queueWait;
    }

    /** Ejecuta la acción con un turno; el turno se libera siempre, incluso si la acción falla. */
    @Override
    public <T> T run(Supplier<T> action) {
        boolean acquired;
        try {
            acquired = permits.tryAcquire(queueWait.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModelBusyException();
        }
        if (!acquired) {
            throw new ModelBusyException();
        }
        try {
            return action.get();
        } finally {
            permits.release();
        }
    }
}
