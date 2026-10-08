package com.localagent.application.dto;

/**
 * Tokens que consumió la consulta, tal como los informa el modelo: lo que se le envió (instrucciones, pregunta y resultados
 * de las herramientas) y lo que generó. Es un dato medido, no estimado.
 */
public record TokenUsage(int promptTokens, int completionTokens) {

    public int totalTokens() {
        return promptTokens + completionTokens;
    }
}
