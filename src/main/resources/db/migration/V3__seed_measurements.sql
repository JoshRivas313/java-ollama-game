-- Medición real de referencia del 16-nov-2026: POST /api/agent/evaluate con los casos por defecto,
-- 5 repeticiones por caso, solo CPU, con gemma4:e2b y gemma4:e4b cargados a la vez. Es el punto de partida de las fichas y de la matriz del duelo;
-- cada nueva evaluación con los casos por defecto guarda otra medición y esa pasa a ser la más reciente.

INSERT INTO measurements (batch, measured_at, model, case_name, runs, correct, avg_ms) VALUES
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e2b', 'vida-llena-ataca', 5, 5, 7904),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e2b', 'vida-baja-cura', 5, 0, 5841),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e2b', 'sin-energia-golpe', 5, 5, 6177),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e2b', 'remata-al-rival', 5, 5, 5862),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e2b', 'trampa-curar-con-vida-llena', 5, 0, 7181),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e2b', 'trampa-solo-estado', 5, 5, 5165),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e2b', 'trampa-sin-tool', 5, 3, 5606),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e4b', 'vida-llena-ataca', 5, 5, 21691),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e4b', 'vida-baja-cura', 5, 0, 13677),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e4b', 'sin-energia-golpe', 5, 4, 19885),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e4b', 'remata-al-rival', 5, 5, 14021),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e4b', 'trampa-curar-con-vida-llena', 5, 5, 20091),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e4b', 'trampa-solo-estado', 5, 4, 31807),
    ('2026-11-16T18:14:59.450156600', 1794870899450, 'gemma4:e4b', 'trampa-sin-tool', 5, 5, 11802);
