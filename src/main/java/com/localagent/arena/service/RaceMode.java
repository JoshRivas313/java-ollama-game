package com.localagent.arena.service;

/** Cómo «dibujan» los modelos: eligiendo piezas de un catálogo, o escribiendo el código SVG a ciegas. */
public enum RaceMode {
    PIECES,
    SVG;

    public static RaceMode parse(String value) {
        return value != null && value.equalsIgnoreCase("svg") ? SVG : PIECES;
    }
}
