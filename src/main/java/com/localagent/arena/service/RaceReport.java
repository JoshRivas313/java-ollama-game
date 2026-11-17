package com.localagent.arena.service;

import java.util.List;

/**
 * El resultado de la carrera. Cada criterio tiene su propio ganador (o null si empatan): no hay un único «mejor»; el parecido con lo
 * pedido lo decide el público.
 *
 * @param speedWinner  quién terminó primero
 * @param cleanWinner  quién tuvo menos piezas descartadas por el servidor
 * @param detailWinner quién dibujó más formas
 */
public record RaceReport(String prompt, List<RaceFinish> results, String speedWinner, String cleanWinner, String detailWinner,
                         String interpretation) {
}
