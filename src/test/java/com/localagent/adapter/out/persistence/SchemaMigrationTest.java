package com.localagent.adapter.out.persistence;

import com.localagent.arena.service.BattleRecord;
import com.localagent.arena.service.BattleResultPort;
import com.localagent.arena.service.Scoreboard;
import com.localagent.support.SqliteJpaTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El esquema lo crea Flyway; Hibernate solo lo valida (el contexto arranca con ddl-auto=validate). */
@SqliteJpaTest
class SchemaMigrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired BattleResultPort results;

    @Test
    void flywayAplicoLaMigracionInicial() {
        Integer ok = jdbc.queryForObject("select count(*) from flyway_schema_history where success = 1 and version = '1'", Integer.class);
        assertEquals(1, ok);
    }

    @Test
    void existeElIndiceDelGanador() {
        List<String> indices = jdbc.queryForList("select name from sqlite_master where type = 'index' and name like 'idx_%'", String.class);
        assertTrue(indices.contains("idx_battle_results_winner"), indices.toString());
    }

    @Test
    void elGanadorSoloAceptaLosValoresDelJuego() {
        DataAccessException e = assertThrows(DataAccessException.class, () -> jdbc.update(
                "insert into battle_results (winner, rounds, player_hp, gemma_hp, finished_at) values ('NADIE', 3, 10, 0, '2026-11-10T10:00:00')"));
        assertTrue(String.valueOf(e.getMessage()).toUpperCase().contains("CHECK"), e.getMessage());
    }

    @Test
    void elMarcadorCuentaLasBatallasTerminadasDeCadaLado() {
        assertEquals(new Scoreboard(0, 0), results.scoreboard());

        LocalDateTime now = LocalDateTime.parse("2026-11-10T10:00:00");
        results.save(new BattleRecord("PLAYER", 4, 35, 0, now));
        results.save(new BattleRecord("GEMMA", 6, 0, 20, now));
        results.save(new BattleRecord("GEMMA", 5, 0, 55, now));

        assertEquals(new Scoreboard(1, 2), results.scoreboard());
    }
}
