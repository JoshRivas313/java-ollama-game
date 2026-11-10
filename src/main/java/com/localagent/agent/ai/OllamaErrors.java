package com.localagent.agent.ai;

import com.localagent.agent.service.AgentExecutionException;
import com.localagent.common.service.ModelUnavailableException;

/**
 * Traduce un fallo al hablar con Ollama a un error de la aplicación con un mensaje que dice qué hacer. El detalle del
 * proveedor queda en la causa (se registra en el log) y no en el mensaje que ve el cliente.
 */
public final class OllamaErrors {

    private OllamaErrors() {
    }

    public static RuntimeException translate(RuntimeException e, String model, String baseUrl) {
        if (isConnectionProblem(e)) {
            return new ModelUnavailableException(
                    "No se pudo conectar con Ollama en " + baseUrl + ". ¿Está corriendo y con el modelo '"
                            + model + "' descargado?", e);
        }
        if (isModelMissing(e)) {
            return new ModelUnavailableException("El modelo '" + model + "' no está descargado en Ollama. "
                    + "Descárgalo con: ollama pull " + model, e);
        }
        return new AgentExecutionException("Error al ejecutar el modelo '" + model + "'", e);
    }

    /** Ollama responde 404 con {"error":"model 'x' not found"} cuando el modelo no está descargado. */
    private static boolean isModelMissing(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            String m = c.getMessage();
            if (m != null && m.contains("404") && m.toLowerCase().contains("not found")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isConnectionProblem(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof java.net.ConnectException || c instanceof java.net.UnknownHostException
                    || c instanceof org.springframework.web.client.ResourceAccessException) {
                return true;
            }
        }
        return false;
    }
}
