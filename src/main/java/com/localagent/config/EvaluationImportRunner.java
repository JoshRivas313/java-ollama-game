package com.localagent.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.localagent.agent.dto.EvaluationReport;
import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.dto.EvaluationReport.ModelSummary;
import com.localagent.agent.dto.EvaluationReportResponse;
import com.localagent.arena.dto.EvaluationImportResult;
import com.localagent.arena.model.InvalidEvaluationException;
import com.localagent.arena.service.EvaluationImportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Importa UNA evaluación que ya se hizo (la respuesta original de {@code POST /api/agent/evaluate}) a SQLite, sin ejecutar ningún modelo.
 * Solo se activa si se le pasa el archivo: {@code --evaluation.import.results=ruta/resultados-raw.json}. Lee la hora y el entorno del
 * {@code meta.json} que está al lado (o de {@code --evaluation.import.meta}), calcula la huella SHA-256 del JSON y deja ese archivo y esa huella
 * como procedencia de cada repetición. Si la evaluación está incompleta, no cuadra o ya estaba guardada, no guarda nada y sale con error.
 * Al terminar apaga la aplicación: es un comando, no un servidor.
 */
@Component
@ConditionalOnProperty("evaluation.import.results")
public class EvaluationImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EvaluationImportRunner.class);

    private final EvaluationImportService importer;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final ConfigurableApplicationContext context;
    private final String resultsPath;
    private final String metaPath;

    public EvaluationImportRunner(EvaluationImportService importer, ObjectMapper mapper, Clock clock, ConfigurableApplicationContext context,
                                  @Value("${evaluation.import.results}") String resultsPath,
                                  @Value("${evaluation.import.meta:}") String metaPath) {
        this.importer = importer;
        this.mapper = mapper;
        this.clock = clock;
        this.context = context;
        this.resultsPath = resultsPath;
        this.metaPath = metaPath;
    }

    @Override
    public void run(ApplicationArguments args) {
        int code = execute();
        System.exit(SpringApplication.exit(context, () -> code));
    }

    /** @return 0 si se importó, 1 si no */
    int execute() {
        try {
            EvaluationImportResult r = importFile(Path.of(resultsPath), metaPath == null || metaPath.isBlank() ? null : Path.of(metaPath));
            String done = "Importada la evaluación " + r.batch() + ": " + r.runs() + " corridas (" + r.errorRuns() + " con error), "
                    + r.aggregateRows() + " filas agregadas. Procedencia: " + r.source();
            log.info(done);
            System.out.println(done);
            return 0;
        } catch (InvalidEvaluationException e) {
            log.error("No se importó nada. {}", e.getMessage());
            e.problems().forEach(p -> System.err.println("  - " + p));
            return 1;
        } catch (IOException | RuntimeException e) {
            log.error("No se pudo importar la evaluación: {}", e.getMessage());
            return 1;
        }
    }

    EvaluationImportResult importFile(Path results, Path metaOrNull) throws IOException {
        Path meta = metaOrNull != null ? metaOrNull : results.resolveSibling("meta.json");
        byte[] bytes = Files.readAllBytes(results);
        EvaluationReport report = toReport(mapper.readValue(bytes, EvaluationReportResponse.class));
        JsonNode info = mapper.readTree(Files.readAllBytes(meta));
        if (!info.hasNonNull("finEvaluacion")) {
            throw new InvalidEvaluationException(java.util.List.of("el meta.json no dice cuándo terminó la evaluación (finEvaluacion)"));
        }
        LocalDateTime measuredAt = LocalDateTime.ofInstant(Instant.parse(info.get("finEvaluacion").asText()), clock.getZone());
        StringBuilder source = new StringBuilder("importada de ").append(results.getFileName()).append(" (sha256 ").append(sha256(bytes)).append(")");
        if (info.hasNonNull("ollamaVersion")) {
            source.append(" · Ollama ").append(info.get("ollamaVersion").asText());
        }
        if (info.hasNonNull("inicioEvaluacion")) {
            source.append(" · evaluación del ").append(info.get("inicioEvaluacion").asText()).append(" (UTC)");
        }
        return importer.importEvaluation(report, measuredAt, source.toString());
    }

    private static EvaluationReport toReport(EvaluationReportResponse raw) {
        var results = raw.results().stream().map(c -> new CaseResult(c.model(), c.caseName(), c.prompt(), c.expectedTools(), c.actualTools(),
                c.correct(), c.verdict(), c.executionTimeMs(), c.message(), c.error())).toList();
        Map<String, ModelSummary> byModel = new LinkedHashMap<>();
        raw.byModel().forEach((model, s) -> byModel.put(model, new ModelSummary(s.cases(), s.correct(), s.accuracy(), s.avgTimeMs(), s.totalTimeMs())));
        return new EvaluationReport(results, byModel);
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
