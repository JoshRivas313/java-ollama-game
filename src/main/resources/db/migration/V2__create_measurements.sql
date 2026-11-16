-- Las mediciones de los modelos (POST /api/agent/evaluate con los casos por defecto): una fila por modelo y caso.
-- Así las cifras que enseña la pantalla salen de datos guardados, no de texto escrito a mano.

CREATE TABLE IF NOT EXISTS measurements (
    id          integer,
    batch       varchar(40) NOT NULL,
    measured_at timestamp   NOT NULL,
    model       varchar(64) NOT NULL,
    case_name   varchar(80) NOT NULL,
    runs        integer     NOT NULL,
    correct     integer     NOT NULL,
    avg_ms      integer     NOT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_measurements_batch ON measurements (batch);
