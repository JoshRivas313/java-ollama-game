package com.localagent.common.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Cabeceras de defensa en profundidad para toda respuesta (auditoría OWASP A05: configuración de seguridad).
 *
 * <ul>
 *   <li>{@code X-Content-Type-Options: nosniff} evita que el navegador adivine tipos de contenido.</li>
 *   <li>{@code X-Frame-Options: DENY} y {@code frame-ancestors 'none'}: la página no puede incrustarse en otro sitio.</li>
 *   <li>{@code Content-Security-Policy}: la página solo carga scripts, estilos y conexiones de su propio origen
 *       (no tiene scripts ni estilos incrustados, por eso la política puede ser estricta).</li>
 *   <li>{@code Cache-Control: no-store} en la API: los datos de inventario cambian y no deben quedar en cachés.</li>
 * </ul>
 * Swagger UI queda fuera de la política CSP porque necesita scripts y estilos incrustados.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
            + "connect-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "no-referrer");
        if (!isSwaggerDocs(path)) {
            response.setHeader("Content-Security-Policy", CSP);
        }
        if (path.startsWith("/api/")) {
            response.setHeader("Cache-Control", "no-store");
        }
        chain.doFilter(request, response);
    }

    private static boolean isSwaggerDocs(String path) {
        return path.startsWith("/swagger-ui") || path.startsWith("/v3/api-docs");
    }
}
