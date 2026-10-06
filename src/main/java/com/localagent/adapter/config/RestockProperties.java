package com.localagent.adapter.config;

import com.localagent.application.config.RestockPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Límites de reposición configurables: agent.restock.* (variables AGENT_RESTOCK_*). */
@ConfigurationProperties(prefix = "agent.restock")
public record RestockProperties(@DefaultValue("1000") int maxQuantityPerItem,
                                @DefaultValue("50") int maxItemsPerOrder) {

    public RestockPolicy toPolicy() {
        return new RestockPolicy(maxQuantityPerItem, maxItemsPerOrder);
    }
}
