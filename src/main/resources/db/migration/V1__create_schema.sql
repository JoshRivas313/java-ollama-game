-- Esquema de la Arena: solo se guarda el resultado de cada batalla terminada (la batalla en curso vive en memoria).
-- Regla de Flyway: una migración ya aplicada no se edita; los cambios nuevos van en V2, V3...

CREATE TABLE IF NOT EXISTS battle_results (
    id          integer,
    winner      varchar(16) NOT NULL CHECK (winner IN ('PLAYER', 'GEMMA')),
    rounds      integer     NOT NULL,
    player_hp   integer     NOT NULL,
    gemma_hp    integer     NOT NULL,
    finished_at timestamp   NOT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_battle_results_winner ON battle_results (winner);
