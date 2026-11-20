package com.localagent.arena.service.impl;

import com.localagent.agent.service.EvaluationScenarioPort;
import com.localagent.arena.model.Battle;
import com.localagent.arena.model.Side;

import java.util.List;
import com.localagent.arena.service.BattleStorePort;

/** Situaciones fijas de la batalla para evaluar a Gemma siempre en las mismas condiciones. */
public class ArenaScenarios implements EvaluationScenarioPort {

    public static final List<String> NAMES = List.of("gemma-vida-llena", "gemma-vida-baja", "gemma-sin-energia",
            "jugador-casi-vencido", "gemma-todo-lleno");

    private final BattleStorePort store;
    /** La batalla que había antes de la primera preparación de esta evaluación (null si no había ninguna). */
    private Battle saved;
    private boolean preparing;

    public ArenaScenarios(BattleStorePort store) {
        this.store = store;
    }

    @Override
    public synchronized void prepare(String scenario) {
        if (!preparing) {   // la primera vez se guarda lo que había, para devolverlo al terminar
            saved = store.current().orElse(null);
            preparing = true;
        }
        store.save(build(store.nextId(), scenario));
    }

    /** Una batalla nueva en esa situación fija, sin tocar el almacén: la carrera de reacción juega en copias propias. */
    public static Battle build(long id, String scenario) {
        return switch (scenario == null ? "" : scenario) {
            // Todo a favor de atacar: la vida está llena, así que curarse sería un error.
            case "gemma-vida-llena" -> Battle.of(id, Side.GEMMA, 100, 30, 100, 30);
            // Vida y energía llenas: curarse, el batido y el botiquín son imposibles; solo quedan jugadas de ataque o el escudo.
            case "gemma-todo-lleno" -> Battle.of(id, Side.GEMMA, 100, 30, 100, 50);
            // Poca vida y energía para curarse.
            case "gemma-vida-baja" -> Battle.of(id, Side.GEMMA, 80, 30, 20, 40);
            // Sin energía: solo el golpe básico es posible.
            case "gemma-sin-energia" -> Battle.of(id, Side.GEMMA, 100, 30, 100, 0);
            // Un golpe más y gana.
            case "jugador-casi-vencido" -> Battle.of(id, Side.GEMMA, 10, 30, 100, 30);
            default -> throw new IllegalArgumentException("Escenario desconocido: " + scenario);
        };
    }

    @Override
    public synchronized void finish() {
        if (!preparing) {
            return;
        }
        if (saved == null) {
            store.clear();
        } else {
            store.save(saved);
        }
        saved = null;
        preparing = false;
    }
}
