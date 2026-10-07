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
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Registra los casos de uso como beans; así la capa application queda libre de Spring. */
@Configuration
@EnableConfigurationProperties({RestockProperties.class, StoreProperties.class})
public class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    AskAgentUseCase askAgentUseCase(AiModelPort model, AgentTracePort trace) {
        return new AskAgentUseCaseImpl(model, trace);
    }

    @Bean
    EvaluateAgentUseCase evaluateAgentUseCase(AskAgentUseCase askAgent) {
        return new EvaluateAgentUseCaseImpl(askAgent);
    }

    @Bean
    GetProductUseCase getProductUseCase(ProductPersistencePort products) {
        return new GetProductUseCaseImpl(products);
    }

    @Bean
    GetLowStockProductsUseCase getLowStockProductsUseCase(ProductPersistencePort products) {
        return new GetLowStockProductsUseCaseImpl(products);
    }

    @Bean
    GetSalesSummaryUseCase getSalesSummaryUseCase(SalePersistencePort sales, ProductPersistencePort products,
                                                  StoreProperties store) {
        return new GetSalesSummaryUseCaseImpl(sales, products, store.currency());
    }

    @Bean
    CreateRestockOrderUseCase createRestockOrderUseCase(RestockOrderPersistencePort orders,
                                                        ProductPersistencePort products, Clock clock,
                                                        RestockProperties limits) {
        return new CreateRestockOrderUseCaseImpl(orders, products, clock, limits.toPolicy());
    }

    @Bean
    GetRestockOrdersUseCase getRestockOrdersUseCase(RestockOrderPersistencePort orders,
                                                    ProductPersistencePort products) {
        return new GetRestockOrdersUseCaseImpl(orders, products);
    }
}
