package com.localagent.arena.tools;

import com.localagent.agent.tools.ToolRunner;
import com.localagent.arena.service.GemmaActionsService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Lo que Gemma puede hacer en la Arena: mirar la batalla y hacer UNA jugada. Estas descripciones son lo único que lee el
 * modelo para decidir qué herramienta llamar. Aquí no hay reglas: cada método solo pasa la petición al caso de uso, y si
 * la jugada no es legal el error vuelve a Gemma como texto.
 */
@Component
public class ArenaTools {

    private final GemmaActionsService actions;
    private final ToolRunner runner;

    ArenaTools(GemmaActionsService actions, ToolRunner runner) {
        this.actions = actions;
        this.runner = runner;
    }

    @Tool(description = "Muestra cómo va la batalla: tu vida y energía, las del rival, si es tu turno y qué jugadas y objetos puedes "
            + "usar ahora (con el motivo si alguno no se puede) y cuántas batallas has ganado y perdido contra esta persona (leído de SQLite). "
            + "No cambia nada: úsala antes de decidir tu jugada.")
    public Object getBattleState() {
        return runner.run("getBattleState", false, actions::state);
    }

    @Tool(description = "Ataca al rival. Es tu jugada del turno: úsala una sola vez. move=golpe hace 15 de daño y no cuesta "
            + "energía; move=rayo hace 30 de daño y cuesta 25 de energía. Si no tienes energía, el servidor lo rechaza.")
    public Object attack(@ToolParam(description = "golpe o rayo") String move) {
        return runner.run("attack", true, java.util.Map.of("move", String.valueOf(move)), () -> actions.attack(move));
    }

    @Tool(description = "Te cura 25 de vida y cuesta 20 de energía. Es tu jugada del turno. Solo tiene sentido si tu vida no "
            + "está completa: con la vida completa el servidor lo rechaza.")
    public Object heal() {
        return runner.run("heal", true, actions::heal);
    }

    @Tool(description = "Usa un objeto de tu mochila y gasta tu turno. item=botiquin recupera 40 de vida (no sirve con la vida completa); "
            + "item=batido recupera 25 de energía (no sirve con la energía al máximo). Tienes pocos: getBattleState dice cuántos quedan.")
    public Object useItem(@ToolParam(description = "botiquin o batido") String item) {
        return runner.run("useItem", true, java.util.Map.of("item", String.valueOf(item)), () -> actions.useItem(item));
    }

    @Tool(description = "Levantas el escudo: el próximo golpe que recibas hará la mitad. Cuesta 10 de energía. Es tu jugada del turno.")
    public Object guard() {
        return runner.run("guard", true, actions::guard);
    }
}
