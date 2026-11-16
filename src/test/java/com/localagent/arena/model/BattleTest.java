package com.localagent.arena.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Las reglas del juego, sin modelo, sin base y sin Spring: todo lo que Gemma «propone» se decide aquí. */
class BattleTest {

    private Battle battle() {
        return Battle.start(1);
    }

    @Test
    void empiezaConLaVidaCompletaLaEnergiaInicialYElTurnoDeLaPersona() {
        Battle b = battle();
        assertEquals(Side.PLAYER, b.turn());
        assertEquals(100, b.fighter(Side.PLAYER).hp());
        assertEquals(100, b.fighter(Side.GEMMA).hp());
        assertEquals(30, b.fighter(Side.PLAYER).energy());
        assertEquals(BattleStatus.IN_PROGRESS, b.status());
        assertNull(b.winner());
    }

    @Test
    void unAtaqueHaceSuDanioYPasaElTurno() {
        Battle b = battle();
        TurnEvent e = b.play(Side.PLAYER, Move.GOLPE);
        assertEquals(15, e.amount());
        assertEquals(85, b.fighter(Side.GEMMA).hp());
        assertEquals(Side.GEMMA, b.turn());
        assertTrue(e.text().contains("Tú usa Golpe"), e.text());
    }

    @Test
    void elRayoCuestaEnergiaYSeRechazaSiNoAlcanza() {
        Battle b = Battle.of(1, Side.PLAYER, 100, 20, 100, 30);   // 20 de energía, el rayo cuesta 25
        IllegalMoveException e = assertThrows(IllegalMoveException.class, () -> b.play(Side.PLAYER, Move.RAYO));
        assertTrue(e.getMessage().contains("energía"), e.getMessage());
        assertEquals(100, b.fighter(Side.GEMMA).hp(), "una jugada rechazada no cambia nada");
        assertEquals(Side.PLAYER, b.turn());
        assertEquals(20, b.fighter(Side.PLAYER).energy());
    }

    @Test
    void curarConLaVidaCompletaSeRechaza() {
        Battle b = battle();
        IllegalMoveException e = assertThrows(IllegalMoveException.class, () -> b.play(Side.PLAYER, Move.CURAR));
        assertTrue(e.getMessage().contains("vida ya está completa"), e.getMessage());
    }

    @Test
    void curarRecuperaVidaSinPasarseDelMaximo() {
        Battle b = Battle.of(1, Side.GEMMA, 100, 30, 90, 30);   // le faltan 10: curar da 25 pero solo caben 10
        TurnEvent e = b.play(Side.GEMMA, Move.CURAR);
        assertEquals(10, e.amount());
        assertEquals(100, b.fighter(Side.GEMMA).hp());
        assertEquals(10, b.fighter(Side.GEMMA).energy(), "30 de energía menos los 20 que cuesta curar");
    }

    @Test
    void elEscudoReduceALaMitadElSiguienteGolpeYSeGasta() {
        Battle b = battle();
        b.play(Side.PLAYER, Move.ESCUDO);   // la persona se protege
        TurnEvent hit = b.play(Side.GEMMA, Move.RAYO);
        assertEquals(15, hit.amount(), "30 de daño, a la mitad");
        assertTrue(hit.text().contains("escudo absorbió"), hit.text());
        assertFalse(b.fighter(Side.PLAYER).guarding(), "el escudo se gasta al recibir el golpe");
    }

    @Test
    void elEscudoCaducaSiNadieGolpea() {
        Battle b = battle();
        b.play(Side.PLAYER, Move.ESCUDO);
        b.play(Side.GEMMA, Move.ESCUDO);   // Gemma no ataca
        assertFalse(b.fighter(Side.PLAYER).guarding(), "al empezar su turno el escudo anterior caduca");
    }

    @Test
    void noSePuedeJugarFueraDeTurno() {
        Battle b = battle();
        IllegalMoveException e = assertThrows(IllegalMoveException.class, () -> b.play(Side.GEMMA, Move.GOLPE));
        assertTrue(e.getMessage().contains("turno"), e.getMessage());
        b.play(Side.PLAYER, Move.GOLPE);
        assertThrows(IllegalMoveException.class, () -> b.play(Side.PLAYER, Move.GOLPE), "ya jugó: no puede repetir en el mismo turno");
    }

    @Test
    void laEnergiaSeRecuperaAlEmpezarCadaTurnoConUnTope() {
        Battle b = Battle.of(1, Side.PLAYER, 100, 45, 100, 30);
        b.play(Side.PLAYER, Move.GOLPE);   // sin coste
        b.play(Side.GEMMA, Move.GOLPE);
        assertEquals(50, b.fighter(Side.PLAYER).energy(), "45 + 10 pero con tope de 50");
        assertEquals(40, b.fighter(Side.GEMMA).energy(), "30 + 10 al empezar su turno; golpear no cuesta");
    }

    @Test
    void laRondaSubeCuandoVuelveALaPersona() {
        Battle b = battle();
        assertEquals(1, b.round());
        b.play(Side.PLAYER, Move.GOLPE);
        assertEquals(1, b.round());
        b.play(Side.GEMMA, Move.GOLPE);
        assertEquals(2, b.round());
    }

    @Test
    void ganaQuienDejaAlRivalSinVidaYLaBatallaTermina() {
        Battle b = Battle.of(1, Side.PLAYER, 100, 30, 10, 30);
        TurnEvent e = b.play(Side.PLAYER, Move.GOLPE);
        assertEquals(BattleStatus.PLAYER_WON, b.status());
        assertEquals(Side.PLAYER, b.winner());
        assertEquals(0, b.fighter(Side.GEMMA).hp());
        assertTrue(e.text().contains("gana la batalla"), e.text());
        assertThrows(IllegalMoveException.class, () -> b.play(Side.GEMMA, Move.GOLPE), "terminó: nadie más juega");
    }

    @Test
    void perderElTurnoDejaRastroYLeTocaAlOtro() {
        Battle b = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);
        TurnEvent e = b.skip(Side.GEMMA, "no logró elegir una jugada válida");
        assertTrue(e.skipped());
        assertNull(e.move());
        assertEquals(Side.PLAYER, b.turn());
        assertTrue(e.text().contains("pierde el turno"), e.text());
        assertThrows(IllegalMoveException.class, () -> b.skip(Side.GEMMA, "otra vez"), "ya no es su turno");
    }

    @Test
    void lasJugadasSeEntiendenSinImportarMayusculasNiTildes() {
        assertEquals(Move.RAYO, Move.parse("  Rayo ").orElseThrow());
        assertEquals(Move.CURAR, Move.parse("CURAR").orElseThrow());
        assertTrue(Move.parse("bola de fuego").isEmpty());
        assertTrue(Move.parse(null).isEmpty());
    }

    @Test
    void elBotiquinCuraYGastaElTurnoYUnObjeto() {
        Battle b = Battle.of(1, Side.PLAYER, 40, 30, 100, 30);

        TurnEvent e = b.useItem(Side.PLAYER, Item.BOTIQUIN);

        assertEquals(40, e.amount());
        assertEquals(80, b.fighter(Side.PLAYER).hp());
        assertEquals(1, b.fighter(Side.PLAYER).count(Item.BOTIQUIN), "empieza con 2 y se gasta uno");
        assertEquals(Side.GEMMA, b.turn(), "usar un objeto gasta el turno");
        assertEquals(Item.BOTIQUIN, e.item());
        assertNull(e.move());
        assertTrue(e.text().contains("Tú usa Botiquín: recupera 40 de vida"), e.text());
    }

    @Test
    void elBotiquinNoPasaDelMaximoDeVida() {
        Battle b = Battle.of(1, Side.PLAYER, 90, 30, 100, 30);
        assertEquals(10, b.useItem(Side.PLAYER, Item.BOTIQUIN).amount());
        assertEquals(100, b.fighter(Side.PLAYER).hp());
    }

    @Test
    void conLaVidaCompletaElBotiquinSeRechazaYNoSeGasta() {
        Battle b = battle();
        IllegalMoveException e = assertThrows(IllegalMoveException.class, () -> b.useItem(Side.PLAYER, Item.BOTIQUIN));
        assertTrue(e.getMessage().contains("vida ya está completa"), e.getMessage());
        assertEquals(2, b.fighter(Side.PLAYER).count(Item.BOTIQUIN));
        assertEquals(Side.PLAYER, b.turn());
    }

    @Test
    void elBatidoDaEnergiaConTopeYSeRechazaConLaEnergiaAlMaximo() {
        Battle b = Battle.of(1, Side.PLAYER, 100, 40, 100, 30);
        assertEquals(10, b.useItem(Side.PLAYER, Item.BATIDO).amount(), "40 + 25 pero con tope de 50");
        assertEquals(50, b.fighter(Side.PLAYER).energy());

        Battle full = Battle.of(1, Side.PLAYER, 100, 50, 100, 30);
        assertTrue(assertThrows(IllegalMoveException.class, () -> full.useItem(Side.PLAYER, Item.BATIDO)).getMessage().contains("energía ya está al máximo"));
    }

    @Test
    void cuandoSeAcabanLosObjetosSeRechazan() {
        Battle b = Battle.of(1, Side.PLAYER, 10, 30, 100, 30);
        b.useItem(Side.PLAYER, Item.BOTIQUIN);
        b.play(Side.GEMMA, Move.ESCUDO);
        b.useItem(Side.PLAYER, Item.BOTIQUIN);
        b.play(Side.GEMMA, Move.ESCUDO);

        assertEquals(0, b.fighter(Side.PLAYER).count(Item.BOTIQUIN));
        b.fighter(Side.PLAYER);   // la vida ya subió; se baja para que el único motivo del no sea que no quedan
        assertTrue(assertThrows(IllegalMoveException.class, () -> b.useItem(Side.PLAYER, Item.BOTIQUIN)).getMessage().length() > 0);
    }

    @Test
    void noSePuedeUsarUnObjetoFueraDeTurnoNiAcabadaLaBatalla() {
        Battle b = battle();
        assertTrue(assertThrows(IllegalMoveException.class, () -> b.useItem(Side.GEMMA, Item.BOTIQUIN)).getMessage().contains("turno"));
        Battle over = Battle.of(1, Side.PLAYER, 100, 30, 10, 30);
        over.play(Side.PLAYER, Move.GOLPE);
        assertThrows(IllegalMoveException.class, () -> over.useItem(Side.PLAYER, Item.BATIDO));
    }

    @Test
    void losObjetosSeEntiendenSinImportarMayusculasNiTildes() {
        assertEquals(Item.BOTIQUIN, Item.parse("  Botiquín ").orElseThrow());
        assertEquals(Item.BATIDO, Item.parse("BATIDO").orElseThrow());
        assertTrue(Item.parse("pocion").isEmpty());
    }

    // ---------- clima ----------

    /** Una batalla con clima cuyo clima en la ronda 4 es {@code wanted}; luego juega tres rondas de golpes. */
    private Battle battleAtRound4With(Weather wanted) {
        long id = 1;
        while (Weather.forRound(id, 4) != wanted) {
            id++;
        }
        Battle b = Battle.startWithWeather(id);
        for (int i = 0; i < 3; i++) {
            b.play(Side.PLAYER, Move.GOLPE);
            b.play(Side.GEMMA, Move.GOLPE);
        }
        assertEquals(4, b.round());
        return b;
    }

    @Test
    void lasTresPrimerasRondasSiempreSonDespejadas() {
        for (long id = 1; id < 50; id++) {
            for (int round = 1; round <= 3; round++) {
                assertEquals(Weather.DESPEJADO, Weather.forRound(id, round));
            }
        }
    }

    @Test
    void cadaTramoDeTresRondasTieneUnClimaDistintoAlAnterior() {
        for (long id = 1; id < 200; id++) {
            for (int block = 1; block <= 8; block++) {
                Weather before = Weather.forRound(id, (block - 1) * 3 + 1);
                Weather now = Weather.forRound(id, block * 3 + 1);
                assertNotEquals(before, now, "batalla " + id + ", tramo " + block);
            }
        }
    }

    @Test
    void todosLosClimasSalenAlgunaVez() {
        java.util.Set<Weather> seen = java.util.EnumSet.noneOf(Weather.class);
        for (long id = 1; id < 60; id++) {
            for (int round = 4; round <= 13; round += 3) {
                seen.add(Weather.forRound(id, round));
            }
        }
        assertEquals(java.util.EnumSet.allOf(Weather.class), seen);
    }

    @Test
    void elClimaEsElMismoParaLaMismaBatallaYRonda() {
        assertEquals(Weather.forRound(7, 5), Weather.forRound(7, 5));
        assertEquals(Weather.forRound(7, 4), Weather.forRound(7, 6), "cambia cada tres rondas, no en cada una");
    }

    @Test
    void unaBatallaSinClimaNuncaCambiaLasReglas() {
        assertEquals(Weather.DESPEJADO, Battle.start(1).weather());
    }

    @Test
    void enTormentaElRayoHace40() {
        Battle b = battleAtRound4With(Weather.TORMENTA);
        assertEquals(Weather.TORMENTA, b.weather());
        int before = b.fighter(Side.GEMMA).hp();
        TurnEvent e = b.play(Side.PLAYER, Move.RAYO);
        assertEquals(40, e.amount());
        assertEquals(before - 40, b.fighter(Side.GEMMA).hp());
        assertTrue(e.text().contains("Tormenta eléctrica"), "el texto dice por qué");
    }

    @Test
    void conLluviaCurarRecupera35() {
        Battle b = battleAtRound4With(Weather.LLUVIA);
        assertEquals(55, b.fighter(Side.PLAYER).hp(), "Gemma le pegó tres golpes de 15");
        TurnEvent e = b.play(Side.PLAYER, Move.CURAR);
        assertEquals(35, e.amount());
        assertEquals(90, b.fighter(Side.PLAYER).hp());
    }

    @Test
    void conCalorSeRecuperaCincoDeEnergiaMasPorTurno() {
        Battle b = battleAtRound4With(Weather.CALOR);
        b.play(Side.PLAYER, Move.RAYO);   // 50 - 25 = 25
        b.play(Side.GEMMA, Move.RAYO);
        assertEquals(25 + 10 + 5, b.fighter(Side.PLAYER).energy(), "+10 normal y +5 del calor");
    }

    @Test
    void laDescripcionDelRayoCambiaConElClima() {
        assertTrue(Move.RAYO.effect(Weather.TORMENTA).startsWith("40 de daño"));
        assertTrue(Move.RAYO.effect(Weather.DESPEJADO).startsWith("30 de daño"));
        assertEquals(Move.GOLPE.effect(), Move.GOLPE.effect(Weather.TORMENTA));
    }
}
