package com.localagent.agent.service;

import java.util.List;
import com.localagent.agent.dto.EvaluationReport;

/** Quien guarda lo que midió una evaluación con los casos por defecto, para poder enseñarlo después. */
public interface EvaluationRecorder {

    EvaluationRecorder NONE = (results, runs) -> { };

    /** @param runs repeticiones por caso con las que se midió */
    void record(List<EvaluationReport.CaseResult> results, int runs);
}
