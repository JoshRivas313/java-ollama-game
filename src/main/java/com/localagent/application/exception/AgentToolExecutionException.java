package com.localagent.application.exception;

public class AgentToolExecutionException extends RuntimeException {

    public AgentToolExecutionException(String tool, Throwable cause) {
        super("Falló la tool '%s': %s".formatted(tool, cause.getMessage()), cause);
    }
}
