package com.localagent.adapter.config;

import com.localagent.application.port.in.AskAgentUseCase;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import com.localagent.application.port.in.EvaluateAgentUseCase;
import com.localagent.application.port.in.GetLowStockProductsUseCase;
import com.localagent.application.port.in.GetProductUseCase;
import com.localagent.application.port.in.GetRestockOrdersUseCase;
import com.localagent.application.port.in.GetSalesSummaryUseCase;
import com.localagent.application.port.out.AgentTracePort;
import com.localagent.application.port.out.AiModelPort;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.RestockOrderPersistencePort;
import com.localagent.application.port.out.SalePersistencePort;
import com.localagent.application.usecase.AskAgentUseCaseImpl;
import com.localagent.application.usecase.CreateRestockOrderUseCaseImpl;
import com.localagent.application.usecase.EvaluateAgentUseCaseImpl;
import com.localagent.application.usecase.GetLowStockProductsUseCaseImpl;
import com.localagent.application.usecase.GetProductUseCaseImpl;
import com.localagent.application.usecase.GetRestockOrdersUseCaseImpl;
import com.localagent.application.usecase.GetSalesSummaryUseCaseImpl;
import com.localagent.application.config.CostEstimator;
import com.localagent.application.config.ModelGate;
import com.localagent.application.port.in.CreateImageUseCase;
import com.localagent.application.port.in.ImageJobUseCase;
import com.localagent.application.usecase.ImageJobService;
import com.localagent.application.port.in.RemoveBackgroundUseCase;
import com.localagent.application.port.out.BackgroundRemovalPort;
import com.localagent.application.usecase.RemoveBackgroundUseCaseImpl;
import com.localagent.application.port.out.ImageDrawerPort;
import com.localagent.application.usecase.CreateImageUseCaseImpl;
import com.localagent.application.port.in.TranscribeAudioUseCase;
import com.localagent.application.port.out.SpeechTranscriberPort;
import com.localagent.application.usecase.TranscribeAudioUseCaseImpl;
import com.localagent.application.usecase.ReadReceiptUseCaseImpl;
import com.localagent.application.port.out.ReceiptExtractorPort;
import com.localagent.application.port.in.ReadReceiptUseCase;
import com.localagent.application.config.ModelPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.util.HashSet;
import java.util.Set;

/** Registra los casos de uso como beans; así la capa application queda libre de Spring. */
@Configuration
@EnableConfigurationProperties({RestockProperties.class, StoreProperties.class, PricingProperties.class, AgentModelProperties.class,
        AgentConcurrencyProperties.class})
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

    @Bean
    AskAgentUseCase askAgentUseCase(AiModelPort model, AgentTracePort trace, ModelPolicy modelPolicy, ModelGate gate) {
        return new AskAgentUseCaseImpl(model, trace, modelPolicy, gate);
    }

    /** Sin transacción a propósito: igual que AskAgentUseCase, no debe retener la única conexión mientras espera al modelo. */
    @Bean
    ReadReceiptUseCase readReceiptUseCase(ReceiptExtractorPort extractor, ProductPersistencePort products,
                                          ModelPolicy modelPolicy, ModelGate gate) {
        return new ReadReceiptUseCaseImpl(extractor, products, modelPolicy, gate);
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

    @Bean
    RemoveBackgroundUseCase removeBackgroundUseCase(BackgroundRemovalPort remover, ModelGate gate) {
        return new RemoveBackgroundUseCaseImpl(remover, gate);
    }

    @Bean
    EvaluateAgentUseCase evaluateAgentUseCase(AskAgentUseCase askAgent) {
        return new EvaluateAgentUseCaseImpl(askAgent);
    }

    @Bean
    GetProductUseCase getProductUseCase(ProductPersistencePort products, PlatformTransactionManager tm) {
        return TransactionalUseCases.readOnly(GetProductUseCase.class, new GetProductUseCaseImpl(products), tm);
    }

    @Bean
    GetLowStockProductsUseCase getLowStockProductsUseCase(ProductPersistencePort products, PlatformTransactionManager tm) {
        return TransactionalUseCases.readOnly(GetLowStockProductsUseCase.class, new GetLowStockProductsUseCaseImpl(products), tm);
    }

    @Bean
    GetSalesSummaryUseCase getSalesSummaryUseCase(SalePersistencePort sales, ProductPersistencePort products,
                                                  StoreProperties store, PlatformTransactionManager tm) {
        return TransactionalUseCases.readOnly(GetSalesSummaryUseCase.class,
                new GetSalesSummaryUseCaseImpl(sales, products, store.currency()), tm);
    }

    @Bean
    CreateRestockOrderUseCase createRestockOrderUseCase(RestockOrderPersistencePort orders,
                                                        ProductPersistencePort products, Clock clock,
                                                        RestockProperties limits, PlatformTransactionManager tm) {
        return TransactionalUseCases.readWrite(CreateRestockOrderUseCase.class,
                new CreateRestockOrderUseCaseImpl(orders, products, clock, limits.toPolicy()), tm);
    }

    @Bean
    GetRestockOrdersUseCase getRestockOrdersUseCase(RestockOrderPersistencePort orders,
                                                    ProductPersistencePort products, PlatformTransactionManager tm) {
        return TransactionalUseCases.readOnly(GetRestockOrdersUseCase.class,
                new GetRestockOrdersUseCaseImpl(orders, products), tm);
    }
}
