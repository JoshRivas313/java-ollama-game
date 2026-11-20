package com.localagent.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.arena.dto.EvaluationImportResult;
import com.localagent.arena.model.InvalidEvaluationException;
import com.localagent.arena.service.EvaluationImportPort;
import com.localagent.arena.service.impl.EvaluationImportServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Importa la evaluación REAL del 20-nov-2026 que está en el repositorio (la respuesta original, sin editar) y comprueba que es completa,
 * que sus totales cuadran y que la huella es la registrada. Si alguien toca ese archivo, esta prueba falla.
 */
class EvaluationImportRunnerTest {

    private static final Path ORIGINAL = Path.of("docs/evaluaciones/2026-11-20/original");
    private static final Clock LIMA = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneId.of("America/Lima"));

    static class FakePort implements EvaluationImportPort {
        final Set<String> existing = new HashSet<>();
        List<CaseResult> saved;
        String source;
        LocalDateTime at;

        @Override public boolean exists(String batch) { return existing.contains(batch); }
        @Override public String save(LocalDateTime measuredAt, String src, List<CaseResult> results) {
            at = measuredAt;
            source = src;
            saved = results;
            existing.add(measuredAt.toString());
            return measuredAt.toString();
        }
    }

    private final FakePort port = new FakePort();

    private EvaluationImportRunner runner(Path results, Path metaOrNull) {
        return new EvaluationImportRunner(new EvaluationImportServiceImpl(port), new ObjectMapper(), LIMA, null,
                results.toString(), metaOrNull == null ? "" : metaOrNull.toString());
    }

    private static String registeredSha(String file) throws IOException {
        return Files.readAllLines(ORIGINAL.resolve("SHA256SUMS.txt")).stream()
                .filter(l -> l.endsWith(file)).map(l -> l.split("\\s+")[0]).findFirst().orElseThrow();
    }

    @Test
    void laEvaluacionOriginalDelRepositorioSeImportaCompletaConSuProcedencia() throws Exception {
        EvaluationImportResult r = runner(ORIGINAL.resolve("resultados-raw.json"), null).importFile(ORIGINAL.resolve("resultados-raw.json"), null);

        assertEquals("2026-11-20T11:59:01.545", r.batch(), "la hora local sale del meta.json (finEvaluacion 16:59:01.545Z, UTC-5)");
        assertEquals(70, r.runs());
        assertEquals(1, r.errorRuns());
        assertEquals(14, r.aggregateRows(), "7 casos x 2 modelos");
        assertTrue(r.source().contains("resultados-raw.json (sha256 " + registeredSha("resultados-raw.json") + ")"), r.source());
        assertTrue(r.source().contains("Ollama 0.40.16"), r.source());
        assertEquals(70, port.saved.size());
        assertEquals(25, port.saved.stream().filter(c -> c.model().equals("gemma4:e2b") && c.correct()).count());
        assertEquals(22, port.saved.stream().filter(c -> c.model().equals("gemma4:e4b") && c.correct()).count());
        assertEquals("ERROR", port.saved.stream().filter(c -> !c.correct() && c.error() != null).findFirst().orElseThrow().verdict());
    }

    @Test
    void elOriginalConservaLaHuellaRegistradaEnSha256Sums() throws Exception {
        for (String file : List.of("resultados-raw.json", "meta.json", "calentamiento-raw.json")) {
            String actual = EvaluationImportRunner.sha256(Files.readAllBytes(ORIGINAL.resolve(file)));
            assertEquals(registeredSha(file), actual, file + " fue modificado: el original no se edita");
        }
    }

    @Test
    void unaImportacionEjecutadaDosVecesNoDuplicaNada() {
        EvaluationImportRunner runner = runner(ORIGINAL.resolve("resultados-raw.json"), null);

        assertEquals(0, runner.execute());
        List<CaseResult> first = port.saved;
        port.saved = null;
        assertEquals(1, runner.execute(), "la segunda vez falla en lugar de duplicar");
        assertNull(port.saved);
        assertEquals(70, first.size());
    }

    @Test
    void unaEvaluacionAdulteradaNoSeImportaNiSiquieraUnaCifra(@TempDir Path tmp) throws Exception {
        String json = Files.readString(ORIGINAL.resolve("resultados-raw.json"));
        String tampered = json.replaceFirst("\"correct\":25", "\"correct\":26");   // el resumen de e2b dice 26 y las corridas suman 25
        assertTrue(!tampered.equals(json), "la prueba tiene que alterar algo");
        Files.writeString(tmp.resolve("resultados-raw.json"), tampered);
        Files.copy(ORIGINAL.resolve("meta.json"), tmp.resolve("meta.json"));

        InvalidEvaluationException e = assertThrows(InvalidEvaluationException.class,
                () -> runner(tmp.resolve("resultados-raw.json"), null).importFile(tmp.resolve("resultados-raw.json"), null));

        assertTrue(e.problems().stream().anyMatch(p -> p.contains("el resumen dice 26 aciertos y las corridas suman 25")), e.problems().toString());
        assertNull(port.saved);
        assertEquals(1, runner(tmp.resolve("resultados-raw.json"), null).execute());
    }

    @Test
    void sinElMetaJsonNoSabeCuandoTermino(@TempDir Path tmp) throws Exception {
        Files.copy(ORIGINAL.resolve("resultados-raw.json"), tmp.resolve("resultados-raw.json"));

        assertEquals(1, runner(tmp.resolve("resultados-raw.json"), null).execute());
        assertNull(port.saved);
    }
}
