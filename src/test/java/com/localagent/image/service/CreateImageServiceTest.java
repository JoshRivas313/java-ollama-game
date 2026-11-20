package com.localagent.image.service;

import com.localagent.image.service.impl.CreateImageServiceImpl;

import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;
import com.localagent.agent.model.Stage;
import com.localagent.common.model.TokenUsage;
import com.localagent.common.model.ModelBusyException;
import com.localagent.common.model.ModelNotAllowedException;
import com.localagent.image.model.InvalidImageException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.image.dto.CreatedImage;
import com.localagent.common.service.impl.ModelGateImpl;

/** El modelo dibuja; el servidor valida la petición antes de tocarlo y NUNCA entrega lo que escribió sin reconstruirlo. */
class CreateImageServiceTest {

    private static final ModelPolicy POLICY = new ModelPolicy(Set.of("gemma4:e2b"));
    private static final String DIBUJO = "<svg viewBox=\"0 0 400 300\"><circle cx=\"200\" cy=\"150\" r=\"80\" fill=\"orange\"/></svg>";
    private final List<String> asked = new ArrayList<>();

    private CreateImageServiceImpl useCase(String modelText) {
        return new CreateImageServiceImpl((description, options) -> { asked.add(description); return new ModelReply(modelText, null, "gemma4:e2b", new TokenUsage(120, 640)); },
                POLICY, new ModelGateImpl(1, Duration.ofMillis(50)));
    }

    @Test
    void devuelveElDibujoReconstruidoElModeloQueLoHizoYElTiempo() {
        CreatedImage img = useCase("Aquí tienes:\n" + DIBUJO).create("un sol naranja", new AgentOptions("gemma4:e2b", false));

        assertTrue(img.svg().startsWith("<svg xmlns=\"http://www.w3.org/2000/svg\""), img.svg());
        assertTrue(img.svg().contains("<circle") && img.svg().contains("fill=\"orange\""));
        assertEquals("gemma4:e2b", img.model());
        assertEquals(0, img.removed());
        assertTrue(img.executionTimeMs() >= 0);
    }

    @Test
    void informaLosTokensDelModeloYLosPasosDelServidorEnOrdenYSumandoElTotal() {
        CreatedImage img = useCase(DIBUJO).create("un sol", AgentOptions.defaults());

        assertEquals(new TokenUsage(120, 640), img.tokens());
        assertEquals(List.of("Modelo", "Reconstruir SVG"), img.stages().stream().map(Stage::name).toList());
        long suma = img.stages().stream().mapToLong(Stage::ms).sum();
        assertTrue(Math.abs(suma - img.executionTimeMs()) <= 1, "los pasos suman el total: " + suma + " vs " + img.executionTimeMs());
    }

    @Test
    void siElModeloNoInformaTokensSeDevuelveNullYNoCero() {
        CreateImageServiceImpl sinCifras = new CreateImageServiceImpl((d, o) -> new ModelReply(DIBUJO, null, "gemma4:e2b"),
                POLICY, new ModelGateImpl(1, Duration.ofMillis(50)));

        assertEquals(null, sinCifras.create("un sol", AgentOptions.defaults()).tokens());
    }

    @Test
    void loQueEscribioElModeloNuncaSaleSinPasarPorElSanitizador() {
        String hostil = "<svg onload=\"alert(1)\"><script>alert(2)</script><circle cx=\"1\" cy=\"1\" r=\"1\" onclick=\"alert(3)\"/></svg>";

        CreatedImage img = useCase(hostil).create("un círculo", AgentOptions.defaults());

        assertFalse(img.svg().contains("script") || img.svg().contains("onload") || img.svg().contains("onclick") || img.svg().contains("alert"), img.svg());
        assertEquals(3, img.removed(), "el script y los dos manejadores de eventos");
    }

    @Test
    void laDescripcionSeLimpiaDeEspaciosYSeEnviaTalCualAlModelo() {
        useCase(DIBUJO).create("   un sol naranja \n", AgentOptions.defaults());

        assertEquals(List.of("un sol naranja"), asked);
    }

    @Test
    void unaDescripcionVaciaOMuyLargaSeRechazaAntesDeTocarAlModelo() {
        assertThrows(InvalidImageException.class, () -> useCase(DIBUJO).create("   ", AgentOptions.defaults()));
        assertThrows(InvalidImageException.class, () -> useCase(DIBUJO).create(null, AgentOptions.defaults()));
        InvalidImageException larga = assertThrows(InvalidImageException.class,
                () -> useCase(DIBUJO).create("x".repeat(CreateImageServiceImpl.MAX_DESCRIPTION + 1), AgentOptions.defaults()));
        assertTrue(larga.getMessage().contains("300"), larga.getMessage());
        assertTrue(asked.isEmpty());

        useCase(DIBUJO).create("x".repeat(CreateImageServiceImpl.MAX_DESCRIPTION), AgentOptions.defaults());
        assertEquals(1, asked.size(), "el máximo exacto se acepta");
    }

    @Test
    void unModeloNoPermitidoSeRechazaAntesDeTocarAlModelo() {
        assertThrows(ModelNotAllowedException.class, () -> useCase(DIBUJO).create("un sol", new AgentOptions("gemma4:31b", false)));
        assertTrue(asked.isEmpty());
    }

    @Test
    void siElModeloNoDevuelveUnDibujoSeDiceConUnMensajeQueAyudaAReintentar() {
        InvalidImageException prosa = assertThrows(InvalidImageException.class,
                () -> useCase("Lo siento, no puedo dibujar eso.").create("un sol", AgentOptions.defaults()));
        assertTrue(prosa.getMessage().contains("SVG"), prosa.getMessage());

        assertThrows(InvalidImageException.class, () -> useCase("").create("un sol", AgentOptions.defaults()));
        assertThrows(InvalidImageException.class, () -> useCase(null).create("un sol", AgentOptions.defaults()));
        assertThrows(InvalidImageException.class, () -> useCase("<svg><script>alert(1)</script></svg>").create("un sol", AgentOptions.defaults()),
                "si solo había un script no queda dibujo");
    }

    @Test
    void comparteElTurnoUnicoDelModeloYSiEstaOcupadoRechazaEnLugarDeEncolar() throws Exception {
        CountDownLatch inside = new CountDownLatch(1), release = new CountDownLatch(1);
        CreateImageServiceImpl useCase = new CreateImageServiceImpl((d, o) -> {
            inside.countDown();
            try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return new ModelReply(DIBUJO, null, "gemma4:e2b");
        }, POLICY, new ModelGateImpl(1, Duration.ofMillis(50)));
        Thread first = new Thread(() -> useCase.create("un sol", AgentOptions.defaults()));
        first.start();
        assertTrue(inside.await(5, TimeUnit.SECONDS));

        assertThrows(ModelBusyException.class, () -> useCase.create("otro sol", AgentOptions.defaults()));

        release.countDown();
        first.join(5000);
    }
}
