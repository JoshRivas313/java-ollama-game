package com.localagent.application.config;

/**
 * Límites de negocio de una orden de reposición. Son la defensa del servidor frente a cualquier origen
 * (API, agente o un modelo que se equivoque): una orden fuera de estos límites se rechaza, sin importar quién la pida.
 *
 * @param maxQuantityPerItem unidades máximas de un mismo producto en una orden
 * @param maxItemsPerOrder   productos distintos máximos en una orden
 */
public record RestockPolicy(int maxQuantityPerItem, int maxItemsPerOrder) {

    public RestockPolicy {
        if (maxQuantityPerItem < 1 || maxItemsPerOrder < 1) {
            throw new IllegalArgumentException("Los límites de reposición deben ser mayores o iguales a 1");
        }
    }

    public static RestockPolicy defaults() {
        return new RestockPolicy(1000, 50);
    }
}
