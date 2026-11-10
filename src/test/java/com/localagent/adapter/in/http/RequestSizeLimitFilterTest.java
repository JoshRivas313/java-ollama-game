package com.localagent.adapter.in.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.localagent.application.usecase.TranscribeAudioUseCaseImpl;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** El tope se aplica antes de leer el cuerpo: es lo que impide que un archivo enorme llene la memoria de una laptop. */
class RequestSizeLimitFilterTest {

    private final RequestSizeLimitFilter filter = new RequestSizeLimitFilter(new ObjectMapper());
    private final FilterChain chain = mock(FilterChain.class);

    private MockHttpServletResponse run(String uri, byte[] body) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        if (body != null) {
            request.setContent(body);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void unCuerpoDentroDelMaximoPasaYElMaximoExactoTambien() throws Exception {
        run("/api/voice/transcribe", new byte[10]);
        run("/api/voice/transcribe", new byte[TranscribeAudioUseCaseImpl.MAX_BYTES]);

        verify(chain, org.mockito.Mockito.times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unCuerpoMayorQueElMaximoSeRechazaConElContratoDeErroresYSinLlamarALaCadena() throws Exception {
        MockHttpServletResponse r = run("/api/voice/transcribe", new byte[TranscribeAudioUseCaseImpl.MAX_BYTES + 1]);

        assertEquals(413, r.getStatus());
        assertTrue(r.getContentType().startsWith("application/json"));
        assertTrue(r.getContentAsString().contains("\"error\":\"PAYLOAD_TOO_LARGE\""), r.getContentAsString());
        assertTrue(r.getContentAsString().contains("\"success\":false"));
        assertEquals("no-store", r.getHeader("Cache-Control"));
        verifyNoInteractions(chain);
    }

    @Test
    void sinContentLengthSeRechazaPorqueUnCuerpoDeTamanoDesconocidoNoSePuedeAcotar() throws Exception {
        MockHttpServletResponse r = run("/api/voice/transcribe", null);

        assertEquals(413, r.getStatus());
        assertTrue(r.getContentAsString().contains("Content-Length"), r.getContentAsString());
        verifyNoInteractions(chain);
    }

    @Test
    void lasDemasRutasNoSeVenAfectadasPorElTope() throws Exception {
        MockHttpServletResponse r = run("/api/agent/query", new byte[TranscribeAudioUseCaseImpl.MAX_BYTES + 1]);

        assertFalse(r.getStatus() == 413);
        verify(chain).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void elRecorteDeFotosTieneSuPropioLimiteAntesDeLeerElCuerpo() throws Exception {
        MockHttpServletResponse r = run("/api/images/remove-background",
                new byte[com.localagent.application.usecase.RemoveBackgroundUseCaseImpl.MAX_BYTES + 1]);
        assertEquals(413, r.getStatus());
        verifyNoInteractions(chain);
    }
}
