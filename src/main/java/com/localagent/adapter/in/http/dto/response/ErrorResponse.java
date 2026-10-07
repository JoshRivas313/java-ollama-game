package com.localagent.adapter.in.http.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Formato único de error de la API.
 *
 * @param error   código estable (ver {@link ErrorCode})
 * @param message texto legible para una persona
 * @param details solo en errores de validación: un elemento por campo inválido, para que un cliente no tenga que
 *                interpretar el texto de {@code message}
 */
public record ErrorResponse(boolean success, String error, String message,
                            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Detail> details) {

    public record Detail(String field, String message) {
    }

    public static ErrorResponse of(ErrorCode code, String message) {
        return new ErrorResponse(false, code.name(), message, List.of());
    }

    public static ErrorResponse of(ErrorCode code, String message, List<Detail> details) {
        return new ErrorResponse(false, code.name(), message, details);
    }
}
