package com.localagent.adapter.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Datos de la tienda: agent.store.* (variable AGENT_STORE_CURRENCY). */
@ConfigurationProperties(prefix = "agent.store")
public record StoreProperties(@DefaultValue("PEN") String currency) {
}
