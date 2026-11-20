package com.localagent.arena.service;

import java.util.List;
import com.localagent.arena.dto.RaceReport;
import com.localagent.arena.model.RaceMode;

public interface RaceUseCase {

    /**
     * Los dos modelos dibujan a la vez el personaje que se describe. Usa el turno único del modelo entero: mientras dura la carrera nadie
     * más puede usar el modelo (los dos modelos se reparten la misma CPU, así que los tiempos no son los de cada uno en solitario).
     */
    RaceReport run(String prompt, List<String> models, RaceMode mode, RaceListener listener);

    /** El modo clásico: los modelos escriben el SVG a ciegas. */
    default RaceReport run(String prompt, List<String> models, RaceListener listener) {
        return run(prompt, models, RaceMode.SVG, listener);
    }
}
