package com.localagent.config;

import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.service.AiModelPort;
import com.localagent.agent.service.AskAgentUseCase;
import com.localagent.agent.service.AskAgentUseCaseImpl;
import com.localagent.agent.service.EvaluateAgentUseCase;
import com.localagent.agent.service.EvaluateAgentUseCaseImpl;
import com.localagent.agent.service.EvaluationScenarioPort;
import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.arena.service.ArenaScenarios;
import com.localagent.arena.service.BenchmarkPort;
import com.localagent.arena.service.CharacterDesignerPort;
import com.localagent.arena.service.RaceUseCase;
import com.localagent.arena.service.RaceUseCaseImpl;
import com.localagent.arena.service.ReactionPort;
import com.localagent.arena.service.ReactionUseCase;
import com.localagent.arena.service.ReactionUseCaseImpl;
import com.localagent.image.service.ImageStreamPort;
import com.localagent.arena.service.BenchmarkUseCase;
import com.localagent.arena.service.BenchmarkUseCaseImpl;
import com.localagent.arena.service.BattleNarratorPort;
import com.localagent.arena.service.BattleResultPort;
import com.localagent.arena.service.BattleStorePort;
import com.localagent.arena.service.BattleSummaryUseCase;
import com.localagent.arena.service.BattleSummaryUseCaseImpl;
import com.localagent.arena.service.BattleUseCase;
import com.localagent.arena.service.BattleUseCaseImpl;
import com.localagent.arena.service.GemmaActionsUseCase;
import com.localagent.arena.service.GemmaActionsUseCaseImpl;
import com.localagent.arena.service.GemmaTurnUseCase;
import com.localagent.arena.service.GemmaTurnUseCaseImpl;
import com.localagent.arena.service.DuelUseCase;
import com.localagent.arena.service.DuelUseCaseImpl;
import com.localagent.common.service.CostEstimator;
import com.localagent.common.service.ModelGate;
import com.localagent.common.service.ModelPolicy;
import com.localagent.image.service.CreateImageUseCase;
import com.localagent.image.service.CreateImageUseCaseImpl;
import com.localagent.image.service.ImageDrawerPort;
import com.localagent.image.service.ImageJobService;
import com.localagent.image.service.ImageJobUseCase;
import com.localagent.voice.service.SpeechTranscriberPort;
import com.localagent.voice.service.TranscribeAudioUseCase;
import com.localagent.voice.service.TranscribeAudioUseCaseImpl;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.HashSet;
import java.util.Set;

/** Registra los casos de uso como beans; así la capa de servicios queda libre de Spring. */
@Configuration
@EnableConfigurationProperties({PricingProperties.class, AgentModelProperties.class, AgentConcurrencyProperties.class})
public class UseCaseConfig {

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
        return new CostEstimator(p.localPowerWatts(), p.electricityPerKwh(), p.cloudInputPerMillion(),
                p.cloudOutputPerMillion(), p.currency());
    }

    @Bean
    ModelGate modelGate(AgentConcurrencyProperties concurrency) {
        return new ModelGate(concurrency.maxConcurrent(), concurrency.queueWait());
    }

    /** Sin transacción a propósito: la llamada al modelo dura segundos y no debe retener la única conexión de SQLite. */
    @Bean
    AskAgentUseCase askAgentUseCase(AiModelPort model, AgentTracePort trace, ModelPolicy modelPolicy, ModelGate gate) {
        return new AskAgentUseCaseImpl(model, trace, modelPolicy, gate);
    }

    /** Sin transacción a propósito: no toca la base y no debe retener la única conexión mientras espera al modelo. */
    @Bean
    TranscribeAudioUseCase transcribeAudioUseCase(SpeechTranscriberPort transcriber, ModelPolicy modelPolicy, ModelGate gate) {
        return new TranscribeAudioUseCaseImpl(transcriber, modelPolicy, gate);
    }

    /** Sin transacción a propósito: no toca la base y no debe retener la única conexión mientras espera al modelo. */
    @Bean
    CreateImageUseCase createImageUseCase(ImageDrawerPort drawer, ModelPolicy modelPolicy, ModelGate gate) {
        return new CreateImageUseCaseImpl(drawer, modelPolicy, gate);
    }

    /**
     * Los dibujos en segundo plano: un hilo virtual por trabajo (esperan al modelo, no calculan) y como mucho 20 recordados.
     * El turno único del modelo sigue siendo el de {@link ModelGate}.
     */
    @Bean
    ImageJobUseCase imageJobUseCase(CreateImageUseCase createImage) {
        return new ImageJobService(createImage, java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor(), 20);
    }

    // ---------- Arena ----------

    @Bean
    BattleUseCase battleUseCase(BattleStorePort store, BattleResultPort results, Clock clock) {
        return new BattleUseCaseImpl(store, results, clock);
    }

    /** Lo que ejecutan las herramientas de Gemma. */
    @Bean
    GemmaActionsUseCase gemmaActionsUseCase(BattleStorePort store, BattleResultPort results, Clock clock) {
        return new GemmaActionsUseCaseImpl(store, results, clock);
    }

    @Bean
    GemmaTurnUseCase gemmaTurnUseCase(AskAgentUseCase askAgent, BattleStorePort store) {
        return new GemmaTurnUseCaseImpl(askAgent, store);
    }

    /** Sin transacción a propósito: espera al modelo y no debe retener la única conexión de SQLite. */
    @Bean
    BattleSummaryUseCase battleSummaryUseCase(BattleNarratorPort narrator, BattleStorePort store, ModelPolicy modelPolicy,
                                              ModelGate gate) {
        return new BattleSummaryUseCaseImpl(narrator, store, modelPolicy, gate);
    }

    @Bean
    EvaluationScenarioPort evaluationScenarioPort(BattleStorePort store) {
        return new ArenaScenarios(store);
    }

    /** Sin transacción a propósito: espera al modelo durante minutos y no debe retener la única conexión de SQLite. */
    @Bean
    DuelUseCase duelUseCase(AskAgentUseCase askAgent, EvaluationScenarioPort scenarios, BattleStorePort store) {
        return new DuelUseCaseImpl(askAgent, scenarios, store);
    }

    /** Sin transacción a propósito: los dos modelos dibujan durante minutos y la carrera usa el turno único del modelo entero. */
    @Bean
    RaceUseCase raceUseCase(ImageStreamPort stream, CharacterDesignerPort designer, ModelPolicy modelPolicy, ModelGate gate) {
        return new RaceUseCaseImpl(stream, designer, modelPolicy, gate);
    }

    /** Igual que la carrera de dibujo: sin transacción y con el turno único del modelo. */
    @Bean
    ReactionUseCase reactionUseCase(ReactionPort port, ModelPolicy modelPolicy, ModelGate gate) {
        return new ReactionUseCaseImpl(port, modelPolicy, gate);
    }

    @Bean
    BenchmarkUseCase benchmarkUseCase(BenchmarkPort port) {
        return new BenchmarkUseCaseImpl(port);
    }

    /** Sin transacción a propósito: espera al modelo durante minutos. La medición se guarda en su propia transacción al final. */
    @Bean
    EvaluateAgentUseCase evaluateAgentUseCase(AskAgentUseCase askAgent, EvaluationScenarioPort scenarios, EvaluationRecorder recorder) {
        return new EvaluateAgentUseCaseImpl(askAgent, scenarios, recorder);
    }
}
