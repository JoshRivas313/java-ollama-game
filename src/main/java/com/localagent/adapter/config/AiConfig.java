package com.localagent.adapter.config;

import com.localagent.adapter.in.ai.InventoryTools;
import com.localagent.adapter.in.ai.RestockTools;
import com.localagent.adapter.in.ai.SalesTools;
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
