package com.localagent.config;

import com.localagent.arena.tools.ArenaTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /** Único punto donde se decide qué tools puede ver el modelo. */
    @Bean
    ChatClient toolChatClient(ChatClient.Builder builder, ArenaTools arena) {
        return builder.clone()
                .defaultTools(arena)
                .build();
    }

    /** Cliente sin tools: solo convierte la respuesta final a un objeto tipado. */
    @Bean
    ChatClient structuringChatClient(ChatClient.Builder builder) {
        return builder.clone().build();
    }
}
