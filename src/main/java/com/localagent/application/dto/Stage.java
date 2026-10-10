package com.localagent.application.dto;

/**
 * Un paso del servidor y lo que tardó, medido con reloj: lo que el usuario ve como "pasos del backend". Los pasos suman el
 * tiempo total (salvo redondeos de milisegundos).
 *
 * @param name nombre corto del paso (por ejemplo "Modelo" o "Verificar")
 * @param ms   duración del paso en milisegundos
 */
public record Stage(String name, long ms) {
}
