package com.localagent.arena.service.impl;

import com.localagent.image.model.SvgSanitizer;
import com.localagent.arena.model.CharacterSheet;
import com.localagent.arena.model.PieceCatalog;

/** Compone las piezas elegidas en un SVG. Lo que sale pasa igualmente por el sanitizador: dos barreras, aunque el catálogo sea nuestro. */
public final class CharacterRenderer {

    private CharacterRenderer() {
    }

    /** @throws com.localagent.image.model.InvalidImageException si no hay ninguna pieza que dibujar */
    public static SvgSanitizer.Result render(PieceCatalog catalog, CharacterSheet sheet) {
        String color = sheet.color() == null ? catalog.defaultColor() : sheet.color();
        String detail = sheet.detail() == null ? catalog.defaultDetail() : sheet.detail();
        StringBuilder svg = new StringBuilder("<svg viewBox=\"" + catalog.viewBox() + "\">");
        for (String slot : catalog.drawOrder()) {
            String piece = sheet.pieces().get(slot);
            if (piece != null && !piece.equals(PieceCatalog.NONE)) {
                svg.append("<g>").append(catalog.fragment(slot, piece, color, detail)).append("</g>");
            }
        }
        svg.append("</svg>");
        return SvgSanitizer.sanitize(svg.toString());
    }
}
