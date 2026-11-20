package com.localagent.arena.model;

import com.localagent.arena.model.CharacterCatalog;
import com.localagent.arena.model.SceneCatalog;

/**
 * Cómo «dibujan» los modelos: eligiendo piezas de un catálogo de personajes o de lugares, o escribiendo el código SVG a ciegas.
 */
public enum RaceMode {
    PIECES,
    SCENE,
    SVG;

    public static RaceMode parse(String value) {
        if (value != null && value.equalsIgnoreCase("svg")) {
            return SVG;
        }
        if (value != null && value.equalsIgnoreCase("lugar")) {
            return SCENE;
        }
        return PIECES;
    }

    /** El catálogo de este modo, o null en el modo SVG (que no usa catálogo). */
    public PieceCatalog catalog() {
        return switch (this) {
            case PIECES -> CharacterCatalog.INSTANCE;
            case SCENE -> SceneCatalog.INSTANCE;
            case SVG -> null;
        };
    }
}
