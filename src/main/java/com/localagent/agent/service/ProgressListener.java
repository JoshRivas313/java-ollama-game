package com.localagent.agent.service;

import com.localagent.agent.model.Progress;

/** Recibe los avances de una consulta. Una implementación no debe lanzar excepciones: un fallo al avisar no rompe la consulta. */
@FunctionalInterface
public interface ProgressListener {

    ProgressListener NONE = progress -> { };

    void on(Progress progress);
}
