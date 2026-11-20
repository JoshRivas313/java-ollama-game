package com.localagent.config;

import com.localagent.image.service.impl.CreateImageServiceImpl;

import com.localagent.arena.service.impl.ReactionServiceImpl;

import com.localagent.arena.service.impl.RaceServiceImpl;

import com.localagent.arena.service.impl.GemmaTurnServiceImpl;

import com.localagent.arena.service.impl.GemmaActionsServiceImpl;

import com.localagent.arena.service.impl.DuelServiceImpl;

import com.localagent.arena.service.impl.BenchmarkServiceImpl;

import com.localagent.arena.service.impl.BattleServiceImpl;

import com.localagent.arena.service.impl.BattleSummaryServiceImpl;

import com.localagent.agent.service.impl.EvaluateAgentServiceImpl;

import com.localagent.agent.service.impl.AskAgentServiceImpl;

import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.service.AiModelPort;
import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.service.EvaluateAgentService;
import com.localagent.agent.service.EvaluationScenarioPort;
import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.arena.service.impl.EvaluationScenarioPortImpl;
import com.localagent.arena.service.BenchmarkPort;
import com.localagent.arena.service.CharacterDesignerPort;
import com.localagent.arena.service.RaceService;
import com.localagent.arena.service.ReactionPort;
import com.localagent.arena.service.ReactionService;
import com.localagent.image.service.ImageStreamPort;
import com.localagent.arena.service.BenchmarkService;
import com.localagent.arena.service.EvaluationHistoryPort;
import com.localagent.arena.service.EvaluationHistoryService;
import com.localagent.arena.service.EvaluationImportPort;
import com.localagent.arena.service.EvaluationImportService;
import com.localagent.arena.service.impl.EvaluationHistoryServiceImpl;
import com.localagent.arena.service.impl.EvaluationImportServiceImpl;
import com.localagent.arena.service.BattleNarratorPort;
import com.localagent.arena.service.BattleResultPort;
import com.localagent.arena.service.BattleStorePort;
import com.localagent.arena.service.BattleSummaryService;
import com.localagent.arena.service.BattleService;
import com.localagent.arena.service.GemmaActionsService;
import com.localagent.arena.service.GemmaTurnService;
import com.localagent.arena.service.DuelService;
import com.localagent.common.service.CostEstimator;
import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import com.localagent.image.service.CreateImageService;
import com.localagent.image.service.ImageDrawerPort;
import com.localagent.image.service.impl.ImageJobServiceImpl;
import com.localagent.image.service.ImageJobService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.HashSet;
import java.util.Set;
import com.localagent.common.service.impl.CostEstimatorImpl;
import com.localagent.common.service.impl.ModelGateImpl;

/** Registra los casos de uso como beans; así la capa de servicios queda libre de Spring. */
@Configuration
@EnableConfigurationProperties({PricingProperties.class, AgentModelProperties.class, AgentConcurrencyProperties.class})
public class ServiceConfig {

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }

    /** Modelos elegibles por consulta: la lista configurada más el modelo por defecto, que siempre se acepta. */
    @Bean
    ModelPolicy modelPolicy(AgentModelProperties models,
                            @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        Set<String> allowed = new HashSet<>(models.allowed());
        allowed.add(defaultModel);
        return new ModelPolicy(allowed);
    }

    @Bean
    CostEstimator costEstimator(PricingProperties p) {
        return new CostEstimatorImpl(p.localPowerWatts(), p.electricityPerKwh(), p.cloudInputPerMillion(),
                p.cloudOutputPerMillion(), p.currency());
    }

    @Bean
    ModelGate modelGate(AgentConcurrencyProperties concurrency) {
        return new ModelGateImpl(concurrency.maxConcurrent(), concurrency.queueWait());
    }

    /** Sin transacción a propósito: la llamada al modelo dura segundos y no debe retener la única conexión de SQLite. */
    @Bean
    AskAgentService askAgentService(AiModelPort model, AgentTracePort trace, ModelPolicy modelPolicy, ModelGate gate) {
        return new AskAgentServiceImpl(model, trace, modelPolicy, gate);
    }

    /** Sin transacción a propósito: no toca la base y no debe retener la única conexión mientras espera al modelo. */
    @Bean
    CreateImageService createImageService(ImageDrawerPort drawer, ModelPolicy modelPolicy, ModelGate gate) {
        return new CreateImageServiceImpl(drawer, modelPolicy, gate);
    }

    /**
     * Los dibujos en segundo plano: un hilo virtual por trabajo (esperan al modelo, no calculan) y como mucho 20 recordados.
     * El turno único del modelo sigue siendo el de {@link ModelGate}.
     */
    @Bean
    ImageJobService imageJobService(CreateImageService createImage) {
        return new ImageJobServiceImpl(createImage, java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor(), 20);
    }

    // ---------- Arena ----------

    @Bean
    BattleService battleService(BattleStorePort store, BattleResultPort results, Clock clock) {
        return new BattleServiceImpl(store, results, clock);
    }

    /** Lo que ejecutan las herramientas de Gemma. */
    @Bean
    GemmaActionsService gemmaActionsService(BattleStorePort store, BattleResultPort results, Clock clock) {
        return new GemmaActionsServiceImpl(store, results, clock);
    }

    @Bean
    GemmaTurnService gemmaTurnService(AskAgentService askAgent, BattleStorePort store) {
        return new GemmaTurnServiceImpl(askAgent, store);
    }

    /** Sin transacción a propósito: espera al modelo y no debe retener la única conexión de SQLite. */
    @Bean
    BattleSummaryService battleSummaryService(BattleNarratorPort narrator, BattleStorePort store, ModelPolicy modelPolicy,
                                              ModelGate gate) {
        return new BattleSummaryServiceImpl(narrator, store, modelPolicy, gate);
    }

    @Bean
    EvaluationScenarioPort evaluationScenarioPort(BattleStorePort store) {
        return new EvaluationScenarioPortImpl(store);
    }

    /** Sin transacción a propósito: espera al modelo durante minutos y no debe retener la única conexión de SQLite. */
    @Bean
    DuelService duelService(AskAgentService askAgent, EvaluationScenarioPort scenarios, BattleStorePort store) {
        return new DuelServiceImpl(askAgent, scenarios, store);
    }

    /** Sin transacción a propósito: los dos modelos dibujan durante minutos y la carrera usa el turno único del modelo entero. */
    @Bean
    RaceService raceService(ImageStreamPort stream, CharacterDesignerPort designer, ModelPolicy modelPolicy, ModelGate gate) {
        return new RaceServiceImpl(stream, designer, modelPolicy, gate);
    }

    /** Igual que la carrera de dibujo: sin transacción y con el turno único del modelo. */
    @Bean
    ReactionService reactionService(ReactionPort port, ModelPolicy modelPolicy, ModelGate gate) {
        return new ReactionServiceImpl(port, modelPolicy, gate);
    }

    @Bean
    BenchmarkService benchmarkService(BenchmarkPort port) {
        return new BenchmarkServiceImpl(port);
    }

    /** Consultar las evaluaciones guardadas: solo lee SQLite, nunca llama al modelo. */
    @Bean
    EvaluationHistoryService evaluationHistoryService(EvaluationHistoryPort port) {
        return new EvaluationHistoryServiceImpl(port);
    }

    @Bean
    EvaluationImportService evaluationImportService(EvaluationImportPort port) {
        return new EvaluationImportServiceImpl(port);
    }

    /** Sin transacción a propósito: espera al modelo durante minutos. La medición se guarda en su propia transacción al final. */
    @Bean
    EvaluateAgentService evaluateAgentService(AskAgentService askAgent, EvaluationScenarioPort scenarios, EvaluationRecorder recorder) {
        return new EvaluateAgentServiceImpl(askAgent, scenarios, recorder);
    }
}
