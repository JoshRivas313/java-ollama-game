package com.localagent.restock.service;

import com.localagent.restock.service.RestockPolicy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RestockPolicyTest {

    @Test
    void losLimitesPorDefectoSonRazonables() {
        RestockPolicy d = RestockPolicy.defaults();
        assertEquals(1000, d.maxQuantityPerItem());
        assertEquals(50, d.maxItemsPerOrder());
    }

    @Test
    void unaConfiguracionInvalidaHaceFallarElArranqueEnLugarDeBloquearTodasLasOrdenes() {
        assertThrows(IllegalArgumentException.class, () -> new RestockPolicy(0, 10));
        assertThrows(IllegalArgumentException.class, () -> new RestockPolicy(10, 0));
        assertThrows(IllegalArgumentException.class, () -> new RestockPolicy(-5, -5));
        assertDoesNotThrow(() -> new RestockPolicy(1, 1));
    }
}
