package com.localagent.agent.service;

public class AgentToolExecutionException extends RuntimeException {

    public AgentToolExecutionException(String tool, Throwable cause) {
        super("Falló la tool '%s': %s".formatted(tool, cause.getMessage()), cause);
    }
}
