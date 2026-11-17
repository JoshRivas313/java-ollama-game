package com.localagent.arena.service;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Las piezas que eligió un modelo, ya verificadas contra el catálogo. Lo que el modelo escribe es solo una lista de líneas
 * «ranura: pieza»; aquí se lee con tolerancia (mayúsculas, tildes, comillas, comas) y todo lo que no existe en el catálogo se
 * descarta y se cuenta como INVENTADO.
 *
 * @param pieces   pieza válida elegida por ranura (puede ser «ninguno»)
 * @param color    color principal (de la paleta), o null si aún no lo dijo
 * @param detail   color de detalle (de la paleta), o null si aún no lo dijo
 * @param invented cuántas líneas pedían algo que no existe en el catálogo
 */
public record CharacterSheet(Map<String, String> pieces, String color, String detail, int invented) {

    private static final Pattern LINE = Pattern.compile("^[\\s\\-*>\"'`{\\[]*([\\p{L}_]+)[*\"'`]*\\s*[:=]\\s*[*\"'`]*(.*?)[*\"'`,}\\]\\s.;]*$");
    private static final Map<String, String> ALIASES = Map.of("espalda", "extra", "accesorio", "extra", "casco", "sombrero",
            "color2", "detalle", "secundario", "detalle", "color_principal", "color", "principal", "color");

    public CharacterSheet {
        pieces = Map.copyOf(pieces);
    }

    /**
     * @param catalog  el catálogo contra el que se verifica lo que eligió
     * @param complete si es false, la última línea se ignora si aún no terminó (el modelo la sigue escribiendo)
     */
    public static CharacterSheet parse(PieceCatalog catalog, String text, boolean complete) {
        Map<String, String> pieces = new LinkedHashMap<>();
        Set<String> inventedSlots = new LinkedHashSet<>();
        String color = null;
        String detail = null;
        if (text != null) {
            String[] lines = text.split("\\R", -1);
            int usable = complete || text.endsWith("\n") ? lines.length : lines.length - 1;
            for (int i = 0; i < usable; i++) {
                Matcher m = LINE.matcher(lines[i]);
                if (!m.matches()) {
                    continue;
                }
                String slot = normalize(m.group(1));
                slot = ALIASES.getOrDefault(slot, slot);
                String value = normalize(m.group(2));
                if (value.isEmpty()) {
                    continue;
                }
                if (slot.equals("color") || slot.equals("detalle")) {
                    if (catalog.hasColor(value)) {
                        if (slot.equals("color")) {
                            color = value;
                        } else {
                            detail = value;
                        }
                        inventedSlots.remove(slot);
                    } else {
                        inventedSlots.add(slot);
                    }
                } else if (catalog.hasSlot(slot)) {
                    if (catalog.hasPiece(slot, value)) {
                        pieces.put(slot, value);
                        inventedSlots.remove(slot);
                    } else {
                        inventedSlots.add(slot);
                    }
                }
            }
        }
        return new CharacterSheet(pieces, color, detail, inventedSlots.size());
    }

    /** Cuántas piezas reales eligió (sin contar «ninguno»). */
    public int pieceCount() {
        return (int) pieces.values().stream().filter(p -> !p.equals(PieceCatalog.NONE)).count();
    }

    /** Cuántos colores distintos eligió. */
    public int colorCount() {
        if (color != null && detail != null) {
            return color.equals(detail) ? 1 : 2;
        }
        return color != null || detail != null ? 1 : 0;
    }

    /** Hay algo que dibujar: al menos una pieza real. */
    public boolean drawable() {
        return pieceCount() > 0;
    }

    private static String normalize(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[*`\"']", "").strip().replaceAll("[\\s\\-]+", "_").replaceAll("_(?:de|del|la|el)_", "_");
    }
}
