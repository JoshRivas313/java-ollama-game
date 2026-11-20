package com.localagent.arena.service.impl;

import java.util.Comparator;
import java.util.List;
import com.localagent.arena.dto.DuelSummary;
import com.localagent.arena.model.DuelSituation;

/** Traduce los números del duelo a una frase que se entienda sin leer tablas. Es texto fijo con los datos: no usa el modelo. */
public final class DuelInterpreter {

    private DuelInterpreter() {
    }

    public static String interpret(DuelSituation situation, List<DuelSummary> summaries) {
        if (summaries.isEmpty()) {
            return "";
        }
        DuelSummary best = summaries.stream().max(Comparator.comparingInt(DuelSummary::correct)).orElseThrow();
        DuelSummary worst = summaries.stream().min(Comparator.comparingInt(DuelSummary::correct)).orElseThrow();
        String answer = situation.answer();
        if (summaries.size() == 1) {
            return "%s eligió bien %d de %d veces (lo correcto era %s). %s".formatted(shortName(best), best.correct(), best.runs(), answer, situation.lesson());
        }
        if (best.correct() == worst.correct()) {
            if (best.correct() == best.runs()) {
                return "Empate: los dos eligieron bien en todas las rondas (%s). En esta situación no se nota la diferencia; "
                        .formatted(answer) + "la medición con más casos sí la enseña.";
            }
            if (best.correct() == 0) {
                return "Ninguno acertó (lo correcto era %s). %s".formatted(answer, situation.lesson());
            }
            return "Empate: los dos acertaron %d de %d veces (lo correcto era %s). %s".formatted(best.correct(), best.runs(), answer, situation.lesson());
        }
        StringBuilder text = new StringBuilder("%s eligió bien %d de %d veces; %s, %d de %d (lo correcto era %s). "
                .formatted(shortName(best), best.correct(), best.runs(), shortName(worst), worst.correct(), worst.runs(), answer));
        if (worst.blocked() > 0) {
            text.append("El servidor frenó %d jugadas de %s. ".formatted(worst.blocked(), shortName(worst)));
        }
        text.append(situation.lesson());
        return text.toString();
    }

    private static String shortName(DuelSummary s) {
        return s.model().replaceFirst("^gemma4:", "");
    }
}
