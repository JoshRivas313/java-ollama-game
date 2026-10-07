package com.localagent.application.exception;

/** El modelo local ya está atendiendo el máximo de consultas simultáneas y no se liberó a tiempo. */
public class ModelBusyException extends RuntimeException {

    public ModelBusyException() {
        super("El modelo local está ocupado con otra consulta. Reintenta en unos segundos.");
    }
}
