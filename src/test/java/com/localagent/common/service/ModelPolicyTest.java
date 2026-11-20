package com.localagent.common.service;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.common.model.ModelNotAllowedException;
import com.localagent.common.model.ModelPolicy;

class ModelPolicyTest {

    private final ModelPolicy policy = new ModelPolicy(Set.of("gemma4:e4b", "gemma4:e2b"));

    @Test
    void aceptaLosModelosPermitidos() {
        assertDoesNotThrow(() -> policy.ensureAllowed("gemma4:e4b"));
        assertDoesNotThrow(() -> policy.ensureAllowed("  gemma4:e2b  "));
    }

    @Test
    void unModeloVacioONuloSignificaElPorDefectoYSiempreSeAcepta() {
        assertDoesNotThrow(() -> policy.ensureAllowed(null));
        assertDoesNotThrow(() -> policy.ensureAllowed(""));
        assertDoesNotThrow(() -> policy.ensureAllowed("   "));
    }

    @Test
    void rechazaUnModeloFueraDeLaListaYDiceCualesSonLosPermitidos() {
        ModelNotAllowedException e = assertThrows(ModelNotAllowedException.class, () -> policy.ensureAllowed("gemma4:31b"));
        assertTrue(e.getMessage().contains("gemma4:31b") && e.getMessage().contains("gemma4:e2b, gemma4:e4b"), e.getMessage());
    }

    @Test
    void ladiferenciaDeMayusculasNoEsUnaPuertaTrasera() {
        assertThrows(ModelNotAllowedException.class, () -> policy.ensureAllowed("GEMMA4:E4B"));
    }
}
