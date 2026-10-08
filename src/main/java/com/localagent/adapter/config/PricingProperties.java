package com.localagent.adapter.config;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Tarifas para estimar el costo de una consulta: agent.pricing.*. Todas valen cero por defecto y entonces no se muestra
 * ningún costo: los precios de los servicios en la nube cambian y no deben quedar fijos en el código.
 */
@Validated
@ConfigurationProperties(prefix = "agent.pricing")
public record PricingProperties(
        @DefaultValue("USD") @Pattern(regexp = "[A-Z]{3}", message = "debe ser un código ISO de 3 letras mayúsculas, por ejemplo USD") String currency,
        @DefaultValue("0") @PositiveOrZero(message = "no puede ser negativa") double localPowerWatts,
        @DefaultValue("0") @PositiveOrZero(message = "no puede ser negativa") double electricityPerKwh,
        @DefaultValue("0") @PositiveOrZero(message = "no puede ser negativa") double cloudInputPerMillion,
        @DefaultValue("0") @PositiveOrZero(message = "no puede ser negativa") double cloudOutputPerMillion) {
}
