package com.localagent.application.dto;

import java.util.List;
import java.util.function.Function;

/** Una página de resultados con el total, para listar sin cargar toda la tabla. */
public record PageResult<T>(List<T> content, int page, int size, long totalElements) {

    public int totalPages() {
        return size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
    }

    public boolean last() {
        return page + 1 >= totalPages();
    }

    public <R> PageResult<R> map(Function<T, R> mapper) {
        return new PageResult<>(content.stream().map(mapper).toList(), page, size, totalElements);
    }
}
