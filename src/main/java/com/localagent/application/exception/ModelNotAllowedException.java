package com.localagent.application.exception;

import java.util.Set;
import java.util.TreeSet;

/** Se pidió un modelo que no está en la lista permitida (cargar un modelo enorme agotaría la RAM de la máquina). */
public class ModelNotAllowedException extends RuntimeException {

    public ModelNotAllowedException(String model, Set<String> allowed) {
        super("El modelo '%s' no está permitido. Modelos permitidos: %s".formatted(model, String.join(", ", new TreeSet<>(allowed))));
    }
}
