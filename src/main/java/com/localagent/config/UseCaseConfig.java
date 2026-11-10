package com.localagent.config;

import com.localagent.agent.service.AskAgentUseCase;
import com.localagent.restock.service.CreateRestockOrderUseCase;
import com.localagent.agent.service.EvaluateAgentUseCase;
import com.localagent.inventory.service.GetLowStockProductsUseCase;
import com.localagent.inventory.service.GetProductUseCase;
import com.localagent.restock.service.GetRestockOrdersUseCase;
import com.localagent.sales.service.GetSalesSummaryUseCase;
import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.service.AiModelPort;
import com.localagent.inventory.service.ProductPersistencePort;
import com.localagent.restock.service.RestockOrderPersistencePort;
import com.localagent.sales.service.SalePersistencePort;
import com.localagent.agent.service.AskAgentUseCaseImpl;
import com.localagent.restock.service.CreateRestockOrderUseCaseImpl;
import com.localagent.agent.service.EvaluateAgentUseCaseImpl;
import com.localagent.inventory.service.GetLowStockProductsUseCaseImpl;
import com.localagent.inventory.service.GetProductUseCaseImpl;
import com.localagent.restock.service.GetRestockOrdersUseCaseImpl;
import com.localagent.sales.service.GetSalesSummaryUseCaseImpl;
import com.localagent.common.service.CostEstimator;
import com.localagent.common.service.ModelGate;
import com.localagent.image.service.CreateImageUseCase;
import com.localagent.image.service.ImageJobUseCase;
import com.localagent.image.service.ImageJobService;
import com.localagent.image.service.RemoveBackgroundUseCase;
import com.localagent.image.service.BackgroundRemovalPort;
import com.localagent.image.service.RemoveBackgroundUseCaseImpl;
import com.localagent.image.service.ImageDrawerPort;
import com.localagent.image.service.CreateImageUseCaseImpl;
import com.localagent.voice.service.TranscribeAudioUseCase;
import com.localagent.voice.service.SpeechTranscriberPort;
import com.localagent.voice.service.TranscribeAudioUseCaseImpl;
import com.localagent.receipt.service.ReadReceiptUseCaseImpl;
import com.localagent.receipt.service.ReceiptExtractorPort;
import com.localagent.receipt.service.ReadReceiptUseCase;
import com.localagent.common.service.ModelPolicy;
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
