package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.function.Function;

/** Contrato de paginación de la API: {content, page, size, totalElements, totalPages, last}. */
public record PageResponse<T>(
        List<T> content,
        @Schema(description = "Número de página, desde 0") int page,
        @Schema(description = "Tamaño de página (máximo 100)") int size,
        long totalElements,
        int totalPages,
        @Schema(description = "true si es la última página") boolean last) {

    public static <S, T> PageResponse<T> from(PageResult<S> result, Function<S, T> mapper) {
        PageResult<T> mapped = result.map(mapper);
        return new PageResponse<>(mapped.content(), mapped.page(), mapped.size(), mapped.totalElements(),
                mapped.totalPages(), mapped.last());
    }
}
