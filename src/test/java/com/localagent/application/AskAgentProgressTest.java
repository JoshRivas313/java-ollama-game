package com.localagent.application;

import com.localagent.application.config.ModelGate;
import com.localagent.application.config.ModelPolicy;
import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.AgentTrace;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.dto.Progress;
import com.localagent.application.exception.ModelBusyException;
import com.localagent.application.port.out.AgentTracePort;
import com.localagent.application.port.out.AiModelPort;
import com.localagent.application.usecase.AskAgentUseCaseImpl;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El aviso de que el modelo empezó llega ANTES de que el modelo trabaje (si no, no serviría para mostrar avance). */
class AskAgentProgressTest {

    private final List<String> order = new ArrayList<>();

    private static AgentTracePort quietTrace(List<String> order) {
        return new AgentTracePort() {
            public void begin() { order.add("trace.begin"); }
            public void toolExecuted(String tool, Object result, boolean write) { }
            public void toolFailed(String tool, String error, boolean write) { }
            public AgentTrace end() { return new AgentTrace(List.of(), Map.of(), List.of(), false); }
        };
    }

    private AskAgentUseCaseImpl useCase(ModelGate gate) {
        AiModelPort model = new AiModelPort() {
            public ModelReply ask(String message, AgentOptions options) { order.add("modelo"); return new ModelReply("ok", null, "m"); }
            public AgentIntent classify(String q, String a, AgentOptions o) { return AgentIntent.OUT_OF_SCOPE; }
            public ModelStatus status() { return null; }
        };
        return new AskAgentUseCaseImpl(model, quietTrace(order), new ModelPolicy(Set.of("m")), gate);
    }

    @Test
    void avisaQueElModeloEmpiezaAntesDeLlamarloYSinOyenteTodoSigueIgual() {
        List<Progress> seen = new ArrayList<>();
        AskAgentUseCaseImpl uc = useCase(new ModelGate(1, Duration.ofMillis(50)));

        uc.ask("hola", AgentOptions.defaults(), p -> { seen.add(p); order.add("aviso:" + p.phase()); });

        assertEquals(List.of("MODEL"), seen.stream().map(Progress::phase).toList());
        assertEquals(List.of("aviso:MODEL", "trace.begin", "modelo"), order, "el aviso va primero");

        order.clear();
        assertEquals("ok", uc.ask("hola", AgentOptions.defaults()).message());
        assertTrue(order.contains("modelo"));
    }

    @Test
    void siNoHayTurnoDelModeloNoSeAvisaDeNadaPorqueNadaEmpezo() throws Exception {
        ModelGate gate = new ModelGate(1, Duration.ZERO);
        AskAgentUseCaseImpl uc = useCase(gate);
        List<Progress> seen = new ArrayList<>();

        // Otra consulta ocupa el turno hasta que se libere.
        Thread holder = new Thread(() -> gate.run(() -> { try { Thread.sleep(500); } catch (InterruptedException ignored) { } return null; }));
        holder.start();
        Thread.sleep(100);

        assertThrows(ModelBusyException.class, () -> uc.ask("hola", AgentOptions.defaults(), seen::add));
        assertTrue(seen.isEmpty(), "sin turno no hubo avance: " + seen);
        holder.join();
    }
}
