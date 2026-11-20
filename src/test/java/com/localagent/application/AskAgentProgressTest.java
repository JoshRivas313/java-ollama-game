package com.localagent.application;

import com.localagent.agent.service.impl.AskAgentServiceImpl;

import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentTrace;
import com.localagent.agent.model.ModelReply;
import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.Progress;
import com.localagent.common.model.ModelBusyException;
import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.service.AiModelPort;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.common.service.impl.ModelGateImpl;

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

    private AskAgentServiceImpl useCase(ModelGate gate) {
        AiModelPort model = new AiModelPort() {
            public ModelReply ask(String message, AgentOptions options) { order.add("modelo"); return new ModelReply("ok", null, "m"); }
            public AgentIntent classify(String q, String a, AgentOptions o) { return AgentIntent.OUT_OF_SCOPE; }
            public ModelStatus status() { return null; }
        };
        return new AskAgentServiceImpl(model, quietTrace(order), new ModelPolicy(Set.of("m")), gate);
    }

    @Test
    void avisaQueElModeloEmpiezaAntesDeLlamarloYSinOyenteTodoSigueIgual() {
        List<Progress> seen = new ArrayList<>();
        AskAgentServiceImpl uc = useCase(new ModelGateImpl(1, Duration.ofMillis(50)));

        uc.ask("hola", AgentOptions.defaults(), p -> { seen.add(p); order.add("aviso:" + p.phase()); });

        assertEquals(List.of("MODEL"), seen.stream().map(Progress::phase).toList());
        assertEquals(List.of("aviso:MODEL", "trace.begin", "modelo"), order, "el aviso va primero");

        order.clear();
        assertEquals("ok", uc.ask("hola", AgentOptions.defaults()).message());
        assertTrue(order.contains("modelo"));
    }

    @Test
    void siNoHayTurnoDelModeloNoSeAvisaDeNadaPorqueNadaEmpezo() throws Exception {
        ModelGate gate = new ModelGateImpl(1, Duration.ZERO);
        AskAgentServiceImpl uc = useCase(gate);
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
