package com.localagent.arena.service;

import com.localagent.image.service.SvgSanitizer;

/** Compone las piezas elegidas en un SVG. Lo que sale pasa igualmente por el sanitizador: dos barreras, aunque el catálogo sea nuestro. */
public final class CharacterRenderer {

    private CharacterRenderer() {
    }

    /** @throws com.localagent.image.model.InvalidImageException si no hay ninguna pieza que dibujar */
    public static SvgSanitizer.Result render(CharacterSheet sheet) {
        String color = sheet.color() == null ? CharacterCatalog.DEFAULT_COLOR : sheet.color();
        String detail = sheet.detail() == null ? CharacterCatalog.DEFAULT_DETAIL : sheet.detail();
        StringBuilder svg = new StringBuilder("<svg viewBox=\"0 0 120 160\">");
        for (String slot : CharacterCatalog.DRAW_ORDER) {
            String piece = sheet.pieces().get(slot);
            if (piece != null && !piece.equals(CharacterCatalog.NONE)) {
                svg.append("<g>").append(CharacterCatalog.fragment(slot, piece, color, detail)).append("</g>");
            }
        }
        svg.append("</svg>");
        return SvgSanitizer.sanitize(svg.toString());
    }
}
