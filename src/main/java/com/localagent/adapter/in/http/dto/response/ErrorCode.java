package com.localagent.adapter.in.http.dto.response;

/**
 * Códigos de error estables que ve el cliente de la API: el nombre de cada valor es el contrato.
 * Viven en el adaptador HTTP porque el dominio no conoce conceptos de HTTP.
 */
public enum ErrorCode {

    // Datos de entrada
    VALIDATION_ERROR,
    MALFORMED_REQUEST,
    MISSING_PARAMETER,
    INVALID_PARAMETER,
    UNSUPPORTED_MEDIA_TYPE,
    PAYLOAD_TOO_LARGE,

    // Reglas de negocio
    PRODUCT_NOT_FOUND,
    BUSINESS_RULE_VIOLATION,

    // Agente y modelo local
    MODEL_BUSY,
    MODEL_NOT_ALLOWED,
    MODEL_UNAVAILABLE,
    AGENT_EXECUTION_ERROR,

    // Ruteo y fallos no previstos
    NOT_FOUND,
    METHOD_NOT_ALLOWED,
    HTTP_ERROR,
    INTERNAL_ERROR
}
