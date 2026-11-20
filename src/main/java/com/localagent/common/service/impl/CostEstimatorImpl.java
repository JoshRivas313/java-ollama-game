package com.localagent.common.service.impl;

import java.util.Optional;
import com.localagent.common.model.TokenUsage;
import com.localagent.common.dto.CostEstimate;
import com.localagent.common.service.CostEstimator;

/**
 * Convierte el consumo de una consulta en un costo estimado. No trae ninguna tarifa: todas vienen de la configuración, y
 * con valores en cero (por defecto) la estimación queda apagada en lugar de inventar cifras con precios que cambian.
 */
public final class CostEstimatorImpl implements CostEstimator {

    private static final double MILLIS_PER_HOUR = 3_600_000d;
    private static final double TOKENS_PER_MILLION = 1_000_000d;

    private final double localPowerWatts;
    private final double electricityPerKwh;
    private final double cloudInputPerMillion;
    private final double cloudOutputPerMillion;
    private final String currency;

    public CostEstimatorImpl(double localPowerWatts, double electricityPerKwh, double cloudInputPerMillion,
                         double cloudOutputPerMillion, String currency) {
        this.localPowerWatts = localPowerWatts;
        this.electricityPerKwh = electricityPerKwh;
        this.cloudInputPerMillion = cloudInputPerMillion;
        this.cloudOutputPerMillion = cloudOutputPerMillion;
        this.currency = currency;
    }

    /** Vacío si no hay nada configurado que estimar. */
    @Override
    public Optional<CostEstimate> estimate(TokenUsage usage, long executionTimeMs) {
        Double local = localPowerWatts > 0 && electricityPerKwh > 0
                ? localPowerWatts / 1000d * (executionTimeMs / MILLIS_PER_HOUR) * electricityPerKwh : null;
        Double cloud = usage != null && (cloudInputPerMillion > 0 || cloudOutputPerMillion > 0)
                ? usage.promptTokens() / TOKENS_PER_MILLION * cloudInputPerMillion
                  + usage.completionTokens() / TOKENS_PER_MILLION * cloudOutputPerMillion : null;
        return local == null && cloud == null ? Optional.empty() : Optional.of(new CostEstimate(currency, local, cloud));
    }
}
