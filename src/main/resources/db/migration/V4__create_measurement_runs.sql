-- El detalle de cada repetición de una evaluación (escenario, modelo, herramientas esperadas y usadas, veredicto, duración y error).
-- `measurements` guarda solo agregados por modelo y caso y NO se toca: las mediciones antiguas siguen siendo agregados y se muestran como tales.
-- Aquí no se inserta ningún dato: las evaluaciones nuevas lo guardan solas y una evaluación ya hecha se importa con EvaluationImportRunner,
-- que valida el JSON original y guarda su procedencia en `source`.

CREATE TABLE IF NOT EXISTS measurement_runs (
    id             integer,
    batch          varchar(40)   NOT NULL,   -- la misma clave que measurements.batch
    model          varchar(64)   NOT NULL,
    case_name      varchar(80)   NOT NULL,   -- escenario, sin el sufijo «#n» de las repeticiones
    run_index      integer       NOT NULL,   -- repetición: 1, 2, 3…
    expected_tools varchar(200)  NOT NULL,   -- separadas por «,»; una alternativa se escribe «attack|useItem»
    actual_tools   varchar(200)  NOT NULL,
    verdict        varchar(24)   NOT NULL,   -- CORRECT | WRONG_TOOL | MISSING_TOOL | UNNECESSARY_TOOL | ERROR
    correct        integer       NOT NULL,   -- 1 acierto, 0 no
    duration_ms    integer       NOT NULL,
    error          varchar(400),             -- solo si la corrida terminó en ERROR
    answer         varchar(2000),            -- lo que respondió el modelo
    source         varchar(300)  NOT NULL,   -- «aplicación» o de dónde se importó (archivo y huella SHA-256)
    PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_measurement_runs_batch ON measurement_runs (batch);
-- Una repetición no puede guardarse dos veces: importar la misma evaluación otra vez falla en lugar de duplicarla.
CREATE UNIQUE INDEX IF NOT EXISTS uq_measurement_runs ON measurement_runs (batch, model, case_name, run_index);
