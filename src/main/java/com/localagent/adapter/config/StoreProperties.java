package com.localagent.adapter.config;

import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Datos de la tienda: agent.store.* (variable AGENT_STORE_CURRENCY). */
@Validated
@ConfigurationProperties(prefix = "agent.store")
public record StoreProperties(
        @DefaultValue("PEN") @Pattern(regexp = "[A-Z]{3}", message = "debe ser un código ISO de 3 letras mayúsculas, por ejemplo PEN") String currency) {
}
