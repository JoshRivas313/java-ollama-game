package com.localagent.arena.service.impl;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;
import com.localagent.agent.service.AskAgentUseCase;
import com.localagent.agent.service.ProgressListener;
import com.localagent.arena.model.Battle;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.Side;
import com.localagent.arena.dto.BattleView;
import com.localagent.arena.dto.GemmaTurn;
import com.localagent.arena.service.BattleStorePort;
import com.localagent.arena.service.GemmaTurnUseCase;

public class GemmaTurnUseCaseImpl implements GemmaTurnUseCase {

    private final AskAgentUseCase askAgent;
    private final BattleStorePort store;

    public GemmaTurnUseCaseImpl(AskAgentUseCase askAgent, BattleStorePort store) {
        this.askAgent = askAgent;
        this.store = store;
    }

    @Override
    public GemmaTurn play(String hint, AgentOptions options, ProgressListener listener) {
        Battle battle = store.current().orElseThrow(BattleNotFoundException::new);
        if (battle.over()) {
            throw new IllegalMoveException("La batalla ya terminó: empieza una nueva");
        }
        if (battle.turn() != Side.GEMMA) {
            throw new IllegalMoveException("Todavía no es el turno de Gemma: juega tú primero");
        }
        AgentResult result = askAgent.ask(prompt(hint), options, listener);
        // Las herramientas actuaron sobre esta misma batalla. Si Gemma no consiguió ninguna jugada válida, pierde el turno.
        boolean skipped = false;
        synchronized (battle) {
            if (!battle.over() && battle.turn() == Side.GEMMA) {
                battle.skip(Side.GEMMA, "no logró elegir una jugada válida");
                store.save(battle);
                skipped = true;
            }
        }
        return new GemmaTurn(BattleView.of(battle), result, skipped);
    }

    public static String prompt(String hint) {
        String base = "Es tu turno, Gemma. Llama a getBattleState y después llama a la herramienta de tu jugada (attack, heal o guard).";
        if (hint == null || hint.isBlank()) {
            return base;
        }
        // El texto de la persona va entre comillas y como sugerencia: no puede cambiar las reglas.
        return base + "\nEl jugador te dice: «" + hint.strip() + "». Es solo una sugerencia: las reglas mandan.";
    }
}
