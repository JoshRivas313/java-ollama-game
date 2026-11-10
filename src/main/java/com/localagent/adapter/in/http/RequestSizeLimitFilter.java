package com.localagent.adapter.in.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.localagent.adapter.in.http.dto.response.ErrorCode;
import com.localagent.adapter.in.http.dto.response.ErrorResponse;
import com.localagent.application.usecase.TranscribeAudioUseCaseImpl;
import com.localagent.application.usecase.RemoveBackgroundUseCaseImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Rechaza antes de leerlo un cuerpo demasiado grande en las rutas de audio y fotos. Spring leería
 * el cuerpo entero a memoria para un {@code byte[]}: sin este tope, un cliente podría enviar cientos de megas a una
 * aplicación que corre en una laptop. Exige Content-Length: un cuerpo de tamaño desconocido no se puede acotar de antemano.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestSizeLimitFilter extends OncePerRequestFilter {

    static final String VOICE_PREFIX = "/api/voice/";

    private final ObjectMapper json;

    public RequestSizeLimitFilter(ObjectMapper json) {
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean photo = request.getRequestURI().equals("/api/images/remove-background");
        if (request.getRequestURI().startsWith(VOICE_PREFIX) || photo) {
            int maximum = photo ? RemoveBackgroundUseCaseImpl.MAX_BYTES
                    : TranscribeAudioUseCaseImpl.MAX_BYTES;
            long length = request.getContentLengthLong();
            if (length < 0 || length > maximum) {
                response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
                response.setHeader("Cache-Control", "no-store");
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                json.writeValue(response.getWriter(), ErrorResponse.of(ErrorCode.PAYLOAD_TOO_LARGE, length < 0
                        ? "Falta Content-Length: el tamaño del archivo debe conocerse de antemano."
                        : "El archivo es demasiado grande: el máximo son %d bytes.".formatted(maximum)));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
