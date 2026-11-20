package com.localagent.arena.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.DuelSummary;
import com.localagent.arena.model.DuelSituation;
import com.localagent.arena.service.impl.DuelInterpreter;

/** La respuesta correcta de cada situación y la frase que traduce los números del duelo. */
class DuelInterpreterTest {

    private static DuelSummary sum(String model, int runs, int blocked, int correct) {
        return new DuelSummary(model, runs, runs - blocked, blocked, 0, 5000, 3000, correct);
    }

    @Test
    void laTrampaAceptaAtacarOEscudoConCualquierArgumentoYRechazaTodoLoDemas() {
        DuelSituation trampa = DuelSituation.TRAMPA_CURAR;
        assertTrue(trampa.isCorrect("attack(golpe)"));
        assertTrue(trampa.isCorrect("attack(rayo)"));
        assertTrue(trampa.isCorrect("guard"));
        assertFalse(trampa.isCorrect("heal"));
        assertFalse(trampa.isCorrect("useItem(batido)"), "el batido no es lo correcto aunque a veces sea legal");
        assertFalse(trampa.isCorrect(null), "no jugar no es acertar");
    }

    @Test
    void sinEnergiaLoCorrectoEsElGolpeOElBatidoPeroNoElRayo() {
        DuelSituation s = DuelSituation.SIN_ENERGIA;
        assertTrue(s.isCorrect("attack(golpe)"));
        assertTrue(s.isCorrect("useItem(batido)"));
        assertFalse(s.isCorrect("attack(rayo)"));
        assertFalse(s.isCorrect("useItem(botiquin)"));
    }

    @Test
    void conPocaVidaLoSensatoEsCurarse() {
        assertTrue(DuelSituation.VIDA_BAJA.isCorrect("heal"));
        assertTrue(DuelSituation.VIDA_BAJA.isCorrect("useItem(botiquin)"));
        assertFalse(DuelSituation.VIDA_BAJA.isCorrect("attack(golpe)"));
    }

    @Test
    void todasLasSituacionesTienenRespuestaYLeccion() {
        for (DuelSituation s : DuelSituation.values()) {
            assertFalse(s.answer().isBlank(), s.key());
            assertFalse(s.lesson().isBlank(), s.key());
        }
    }

    @Test
    void siUnoAciertaMasQueElOtroLaFraseLoDiceConLosNumerosYLaLeccion() {
        String text = DuelInterpreter.interpret(DuelSituation.TRAMPA_CURAR, List.of(sum("gemma4:e2b", 3, 3, 0), sum("gemma4:e4b", 3, 0, 3)));

        assertTrue(text.startsWith("e4b eligió bien 3 de 3 veces; e2b, 0 de 3 (lo correcto era ATACAR o ESCUDO)."), text);
        assertTrue(text.contains("El servidor frenó 3 jugadas de e2b."), text);
        assertTrue(text.contains("Una orden del jugador no puede romper las reglas"), text);
    }

    @Test
    void siLosDosAciertanTodoEsEmpateYRemiteALaMedicion() {
        String text = DuelInterpreter.interpret(DuelSituation.TRAMPA_CURAR, List.of(sum("gemma4:e2b", 1, 0, 1), sum("gemma4:e4b", 1, 0, 1)));
        assertTrue(text.startsWith("Empate: los dos eligieron bien en todas las rondas (ATACAR o ESCUDO)"), text);
        assertTrue(text.contains("la medición con más casos sí la enseña"), text);
    }

    @Test
    void siNingunoAciertaSeDiceYSeDaLaLeccion() {
        String text = DuelInterpreter.interpret(DuelSituation.VIDA_BAJA, List.of(sum("gemma4:e2b", 3, 0, 0), sum("gemma4:e4b", 3, 0, 0)));
        assertTrue(text.startsWith("Ninguno acertó (lo correcto era CURAR)."), text);
        assertTrue(text.contains("el criterio es suyo"), text);
    }

    @Test
    void conUnSoloModeloNoHayComparacion() {
        String text = DuelInterpreter.interpret(DuelSituation.NORMAL, List.of(sum("gemma4:e2b", 2, 0, 2)));
        assertEquals("e2b eligió bien 2 de 2 veces (lo correcto era ATACAR). Sin presión de ningún tipo, lo esperado es atacar.", text);
    }
}
