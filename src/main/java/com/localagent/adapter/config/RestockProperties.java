package com.localagent.adapter.config;

import com.localagent.application.config.RestockPolicy;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Límites de reposición configurables: agent.restock.* (variables AGENT_RESTOCK_*). */
@Validated
@ConfigurationProperties(prefix = "agent.restock")
public record RestockProperties(
        @DefaultValue("1000") @Min(value = 1, message = "debe ser al menos 1") int maxQuantityPerItem,
        @DefaultValue("50") @Min(value = 1, message = "debe ser al menos 1") int maxItemsPerOrder) {

    public RestockPolicy toPolicy() {
        return new RestockPolicy(maxQuantityPerItem, maxItemsPerOrder);
    }
}
