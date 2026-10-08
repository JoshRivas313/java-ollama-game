package com.localagent.application;

import com.localagent.application.config.CostEstimator;
import com.localagent.application.dto.CostEstimate;
import com.localagent.application.dto.TokenUsage;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El costo es una estimación con tarifas que pone quien despliega: sin tarifas no hay costo, y con ellas las cuentas se
 * pueden comprobar a mano.
 */
class CostEstimatorTest {

    private static final TokenUsage USAGE = new TokenUsage(2_000_000, 500_000);

    @Test
    void sinTarifasNoHayEstimacionNiSeInventaUnaCifra() {
        assertEquals(Optional.empty(), new CostEstimator(0, 0, 0, 0, "USD").estimate(USAGE, 60_000));
    }

    @Test
    void elCostoEnLaNubeEsTokensPorTarifaDeEntradaMasTokensPorTarifaDeSalida() {
        // 2 M de entrada a 3 por millón = 6; 0,5 M de salida a 15 por millón = 7,5
        CostEstimate c = new CostEstimator(0, 0, 3, 15, "USD").estimate(USAGE, 1_000).orElseThrow();

        assertEquals(13.5, c.cloud(), 1e-9);
        assertNull(c.local(), "sin potencia ni tarifa eléctrica no hay costo local");
        assertEquals("USD", c.currency());
    }

    @Test
    void elCostoLocalEsPotenciaPorTiempoPorTarifaElectrica() {
        // 60 W durante 1 hora = 0,06 kWh; a 0,5 por kWh = 0,03
        CostEstimate c = new CostEstimator(60, 0.5, 0, 0, "PEN").estimate(USAGE, 3_600_000).orElseThrow();

        assertEquals(0.03, c.local(), 1e-9);
        assertNull(c.cloud(), "sin precios de la nube no hay comparación");
    }

    @Test
    void necesitaLasDosPartesDelCostoLocalPorqueUnaSolaNoEstimaNada() {
        assertTrue(new CostEstimator(60, 0, 0, 0, "USD").estimate(USAGE, 1_000).isEmpty());
        assertTrue(new CostEstimator(0, 0.5, 0, 0, "USD").estimate(USAGE, 1_000).isEmpty());
    }

    @Test
    void sinTokensDelModeloNoSeEstimaLaNubePeroSiElCostoLocal() {
        CostEstimate c = new CostEstimator(60, 0.5, 3, 15, "USD").estimate(null, 3_600_000).orElseThrow();

        assertNull(c.cloud(), "sin tokens medidos no hay nada que multiplicar");
        assertEquals(0.03, c.local(), 1e-9);
    }

    @Test
    void unaConsultaCortaCuestaMuchoMenosQueUnaLarga() {
        CostEstimator e = new CostEstimator(60, 0.5, 3, 15, "USD");
        assertTrue(e.estimate(USAGE, 5_000).orElseThrow().local() < e.estimate(USAGE, 50_000).orElseThrow().local());
    }
}
