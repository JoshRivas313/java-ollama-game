package com.localagent.application.dto;

/** Qué página pedir. Sin Spring: la capa de aplicación no conoce Pageable. */
public record PageQuery(int page, int size) {

    public PageQuery {
        if (page < 0 || size < 1) {
            throw new IllegalArgumentException("page debe ser >= 0 y size >= 1");
        }
    }
}
