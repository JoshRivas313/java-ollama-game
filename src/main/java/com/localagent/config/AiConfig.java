package com.localagent.config;

import com.localagent.inventory.tools.InventoryTools;
import com.localagent.restock.tools.RestockTools;
import com.localagent.sales.tools.SalesTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /** Único punto donde se decide qué tools puede ver el modelo. */
    @Bean
    ChatClient toolChatClient(ChatClient.Builder builder, InventoryTools inventory, SalesTools sales,
                              RestockTools restock) {
        return builder.clone().defaultTools(inventory, sales, restock).build();
    }

    /** Cliente sin tools: solo convierte la respuesta final a un objeto tipado. */
    @Bean
    ChatClient structuringChatClient(ChatClient.Builder builder) {
        return builder.clone().build();
    }
}
