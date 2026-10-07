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

    // Reglas de negocio
    PRODUCT_NOT_FOUND,
    INVALID_OPERATION,
    DOMAIN_ERROR,

    // Agente y modelo local
    MODEL_NOT_ALLOWED,
    MODEL_UNAVAILABLE,
    AGENT_EXECUTION_ERROR,

    // Ruteo y fallos no previstos
    NOT_FOUND,
    METHOD_NOT_ALLOWED,
    HTTP_ERROR,
    INTERNAL_ERROR
}
