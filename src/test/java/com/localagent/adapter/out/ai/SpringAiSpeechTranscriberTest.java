package com.localagent.adapter.out.ai;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.exception.AgentExecutionException;
import com.localagent.application.exception.ModelUnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.ThinkOption;
import org.springframework.web.client.ResourceAccessException;

import java.net.ConnectException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * El transcriptor sin Ollama: se simula el ChatClient para comprobar lo que le pide al modelo (el audio como medio, sin razonar,
 * con el modelo elegido) y cómo traduce lo que recibe y los errores.
 */
class SpringAiSpeechTranscriberTest {

    private final ChatClient client = mock(ChatClient.class, RETURNS_DEEP_STUBS);
    private final SpringAiSpeechTranscriber transcriber = new SpringAiSpeechTranscriber(client, "http://localhost:1", "gemma4:e4b");
    private final ArgumentCaptor<OllamaChatOptions> options = ArgumentCaptor.forClass(OllamaChatOptions.class);

    private void clientReturns(String text) {
        when(client.prompt().user(any(java.util.function.Consumer.class)).options(options.capture()).call().content()).thenReturn(text);
    }

    @Test
    void devuelveElTextoSinEspaciosYElModeloQueLoHizo() {
        clientReturns("  Cuántas unidades quedan \n");

        ModelReply r = transcriber.transcribe(new byte[]{1, 2, 3}, new AgentOptions("gemma4:e2b", false));

        assertEquals("Cuántas unidades quedan", r.text());
        assertEquals("gemma4:e2b", r.model());
        assertEquals("gemma4:e2b", options.getValue().getModel());
    }

    @Test
    void sinModeloIndicadoUsaElPorDefectoYSinRazonarParaNoMultiplicarLaLatencia() {
        clientReturns("hola");

        ModelReply r = transcriber.transcribe(new byte[]{1}, new AgentOptions(null, false));

        assertEquals("gemma4:e4b", r.model());
        assertEquals(ThinkOption.ThinkBoolean.DISABLED, options.getValue().getThinkOption());
    }

    @Test
    void unaRespuestaNulaDelModeloSeConvierteEnTextoVacio() {
        clientReturns(null);
        assertEquals("", transcriber.transcribe(new byte[]{1}, new AgentOptions(null, false)).text());
    }

    @Test
    void conOllamaApagadoOConElModeloSinDescargarSeDaElMensajeQueDiceQueHacer() {
        var call = client.prompt().user(any(java.util.function.Consumer.class)).options(options.capture()).call();

        doThrow(new ResourceAccessException("I/O error", new ConnectException("Connection refused"))).when(call).content();
        ModelUnavailableException apagado = assertThrows(ModelUnavailableException.class,
                () -> transcriber.transcribe(new byte[]{1}, new AgentOptions(null, false)));
        assertTrue(apagado.getMessage().contains("http://localhost:1"), apagado.getMessage());

        doThrow(new RuntimeException("HTTP 404 - {\"error\":\"model 'x' not found\"}")).when(call).content();
        ModelUnavailableException sinModelo = assertThrows(ModelUnavailableException.class,
                () -> transcriber.transcribe(new byte[]{1}, new AgentOptions("x", false)));
        assertTrue(sinModelo.getMessage().contains("ollama pull x"), sinModelo.getMessage());
    }

    @Test
    void otroFalloDelProveedorNoFiltraSuTextoInterno() {
        var call = client.prompt().user(any(java.util.function.Consumer.class)).options(options.capture()).call();
        doThrow(new RuntimeException("HTTP 500 - secreto interno del proveedor")).when(call).content();

        AgentExecutionException e = assertThrows(AgentExecutionException.class,
                () -> transcriber.transcribe(new byte[]{1}, new AgentOptions(null, false)));

        assertFalse(e.getMessage().contains("secreto"), e.getMessage());
    }
}
