package com.localagent.image.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte lo que el modelo lleva escrito hasta ahora (un SVG a medias) en un SVG completo que se pueda reconstruir y mostrar: corta
 * en la última etiqueta terminada y cierra las que quedaron abiertas. No es de fiar: el resultado pasa igualmente por {@link SvgSanitizer}.
 */
public final class PartialSvg {

    private static final Pattern TAG = Pattern.compile("<(/?)([A-Za-z][A-Za-z0-9:_-]*)([^<>]*?)(/?)>");

    private PartialSvg() {
    }

    /** @return el SVG parcial cerrado, o vacío si todavía no hay ninguna etiqueta terminada */
    public static Optional<String> snapshot(String text) {
        if (text == null) {
            return Optional.empty();
        }
        int start = text.toLowerCase(Locale.ROOT).indexOf("<svg");
        if (start < 0) {
            return Optional.empty();
        }
        String body = text.substring(start);
        Matcher m = TAG.matcher(body);
        Deque<String> open = new ArrayDeque<>();
        int end = -1;
        while (m.find()) {
            String name = m.group(2);
            if (!m.group(1).isEmpty()) {                      // etiqueta de cierre
                if (open.contains(name)) {
                    while (!open.isEmpty() && !open.pop().equals(name)) {
                        // se cierran también las que quedaron abiertas dentro
                    }
                }
            } else if (m.group(4).isEmpty()) {                // etiqueta de apertura
                open.push(name);
            }
            end = m.end();
            if (open.isEmpty()) {                             // ya se cerró el svg: lo que siga no importa
                break;
            }
        }
        if (end < 0) {
            return Optional.empty();
        }
        StringBuilder out = new StringBuilder(body.substring(0, end));
        while (!open.isEmpty()) {
            out.append("</").append(open.pop()).append('>');
        }
        return Optional.of(out.toString());
    }
}
