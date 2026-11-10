package com.localagent.adapter.config;

import com.localagent.config.AgentConcurrencyProperties;
import com.localagent.config.AgentModelProperties;
import com.localagent.config.PricingProperties;
import com.localagent.config.RestockProperties;
import com.localagent.config.StoreProperties;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La configuración tipada se valida al arrancar: un valor inválido hace fallar el inicio con un mensaje que dice qué
 * propiedad está mal, en lugar de descubrirse cuando alguien usa la API.
 */
class ConfigurationPropertiesTest {

    @Configuration
    @EnableConfigurationProperties({RestockProperties.class, StoreProperties.class, PricingProperties.class, AgentModelProperties.class,
            AgentConcurrencyProperties.class})
    static class PropertiesOnly {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(PropertiesOnly.class);

    @Test
    void sinNingunaPropiedadSeUsanLosValoresPorDefecto() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(RestockProperties.class).maxQuantityPerItem()).isEqualTo(1000);
            assertThat(ctx.getBean(RestockProperties.class).maxItemsPerOrder()).isEqualTo(50);
            assertThat(ctx.getBean(StoreProperties.class).currency()).isEqualTo("PEN");
            assertThat(ctx.getBean(AgentModelProperties.class).allowed()).containsExactly("gemma4:e2b", "gemma4:e4b");
            assertThat(ctx.getBean(AgentConcurrencyProperties.class).maxConcurrent()).isEqualTo(1);
            assertThat(ctx.getBean(AgentConcurrencyProperties.class).queueWait()).isEqualTo(Duration.ofSeconds(2));
        });
    }

    @Test
    void lasTarifasDeCostoVienenApagadasPorDefecto() {
        runner.run(ctx -> {
            PricingProperties p = ctx.getBean(PricingProperties.class);
            assertThat(p.localPowerWatts()).isZero();
            assertThat(p.electricityPerKwh()).isZero();
            assertThat(p.cloudInputPerMillion()).isZero();
            assertThat(p.cloudOutputPerMillion()).isZero();
            assertThat(p.currency()).isEqualTo("USD");
        });
    }

    @Test
    void lasTarifasConfiguradasSeEnlazanYLasNegativasOLasMonedasInvalidasFallanAlArrancar() {
        runner.withPropertyValues("agent.pricing.currency=PEN", "agent.pricing.local-power-watts=45",
                "agent.pricing.electricity-per-kwh=0.9", "agent.pricing.cloud-input-per-million=1.5",
                "agent.pricing.cloud-output-per-million=6").run(ctx -> {
            PricingProperties p = ctx.getBean(PricingProperties.class);
            assertThat(p.currency()).isEqualTo("PEN");
            assertThat(p.localPowerWatts()).isEqualTo(45.0);
            assertThat(p.cloudOutputPerMillion()).isEqualTo(6.0);
        });
        runner.withPropertyValues("agent.pricing.cloud-input-per-million=-1").run(ctx ->
                assertThat(ctx).hasFailed().getFailure().rootCause().hasMessageContaining("no puede ser negativa"));
        runner.withPropertyValues("agent.pricing.currency=dolares").run(ctx ->
                assertThat(ctx).hasFailed().getFailure().rootCause().hasMessageContaining("código ISO"));
    }

    @Test
    void losValoresValidosSeEnlazanConSusUnidades() {
        runner.withPropertyValues("agent.restock.max-quantity-per-item=250", "agent.restock.max-items-per-order=5",
                "agent.store.currency=USD", "agent.models.allowed=gemma4:e2b,llama3.2:3b",
                "agent.concurrency.max-concurrent=2", "agent.concurrency.queue-wait=500ms").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(RestockProperties.class).maxQuantityPerItem()).isEqualTo(250);
            assertThat(ctx.getBean(StoreProperties.class).currency()).isEqualTo("USD");
            assertThat(ctx.getBean(AgentModelProperties.class).allowed()).isEqualTo(List.of("gemma4:e2b", "llama3.2:3b"));
            assertThat(ctx.getBean(AgentConcurrencyProperties.class).queueWait()).isEqualTo(Duration.ofMillis(500));
        });
    }

    @Test
    void limitesDeReposicionMenoresAUnoFallanAlArrancar() {
        runner.withPropertyValues("agent.restock.max-quantity-per-item=0").run(ctx ->
                assertThat(ctx).hasFailed().getFailure().rootCause().hasMessageContaining("debe ser al menos 1"));
        runner.withPropertyValues("agent.restock.max-items-per-order=-3").run(ctx ->
                assertThat(ctx).hasFailed());
    }

    @Test
    void laMonedaDebeSerUnCodigoDeTresLetrasMayusculas() {
        for (String invalid : List.of("pen", "PE", "SOLES", "P3N")) {
            runner.withPropertyValues("agent.store.currency=" + invalid).run(ctx ->
                    assertThat(ctx).as(invalid).hasFailed());
        }
        runner.withPropertyValues("agent.store.currency=EUR").run(ctx -> assertThat(ctx).hasNotFailed());
    }

    @Test
    void laListaDeModelosNoAdmiteNombresVaciosNiFormatosRaros() {
        runner.withPropertyValues("agent.models.allowed=gemma4:e2b,,gemma4:e4b").run(ctx -> assertThat(ctx).hasFailed());
        runner.withPropertyValues("agent.models.allowed=../../etc/passwd x").run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void laConcurrenciaExigeAlMenosUnTurnoYUnaEsperaNoNegativa() {
        runner.withPropertyValues("agent.concurrency.max-concurrent=0").run(ctx -> assertThat(ctx).hasFailed());
        runner.withPropertyValues("agent.concurrency.queue-wait=-1s").run(ctx -> assertThat(ctx).hasFailed());
        runner.withPropertyValues("agent.concurrency.queue-wait=0s").run(ctx -> assertThat(ctx).hasNotFailed());
    }
}
