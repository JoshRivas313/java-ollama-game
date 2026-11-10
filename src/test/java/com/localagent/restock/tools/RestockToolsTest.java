package com.localagent.restock.tools;

import com.localagent.agent.tools.ToolRunner;

import com.localagent.agent.service.AgentTrace;
import com.localagent.restock.service.RestockItemCommand;
import com.localagent.restock.service.RestockOrderResult;
import com.localagent.restock.service.RestockTargetCommand;
import com.localagent.restock.service.CreateRestockOrderUseCase;
import com.localagent.agent.service.AgentTracePort;
import com.localagent.restock.model.RestockNotNeededException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El adaptador de la herramienta: traduce lo que manda el modelo y deja rastro, sin lógica de negocio propia. */
class RestockToolsTest {

    private final List<String> ok = new ArrayList<>();
    private final List<String> failed = new ArrayList<>();
    private List<RestockTargetCommand> received;

    private final AgentTracePort trace = new AgentTracePort() {
        public void begin() { }
        public void toolExecuted(String tool, Object result, boolean write) { ok.add(tool + (write ? " (escritura)" : "")); }
        public void toolFailed(String tool, String error, boolean write) { failed.add(tool + ": " + error); }
        public AgentTrace end() { return null; }
    };

    private RestockTools tools(CreateRestockOrderUseCase useCase) {
        return new RestockTools(useCase, new ToolRunner(trace));
    }

    private static CreateRestockOrderUseCase useCase(java.util.function.Function<List<RestockTargetCommand>, RestockOrderResult> f) {
        return new CreateRestockOrderUseCase() {
            public RestockOrderResult create(List<RestockItemCommand> items) { throw new UnsupportedOperationException(); }
            public RestockOrderResult createToTarget(List<RestockTargetCommand> targets) { return f.apply(targets); }
        };
    }

    @Test
    void traduceElObjetivoDelModeloYDejaRastro() {
        RestockOrderResult order = new RestockOrderResult(1L, "CREATED", LocalDateTime.now(),
                List.of(new RestockOrderResult.Item(2, "Teclado Logitech", 3, 17)));
        RestockTools t = tools(useCase(targets -> { received = targets; return order; }));

        Object result = t.createRestockOrder(List.of(new RestockTools.RestockItem(2, 20), new RestockTools.RestockItem(3, 20)));

        assertEquals(List.of(new RestockTargetCommand(2, 20), new RestockTargetCommand(3, 20)), received);
        assertEquals(order, result);
        assertEquals(List.of("createRestockOrder (escritura)"), ok);   // la herramienta se registra como escritura
        assertTrue(failed.isEmpty());
    }

    @Test
    void unErrorDeNegocioLlegaAlModeloComoTextoYQuedaRegistrado() {
        RestockTools t = tools(useCase(targets -> {
            throw new RestockNotNeededException("Mouse MX Master ya alcanza el objetivo");
        }));

        Object result = t.createRestockOrder(List.of(new RestockTools.RestockItem(3, 2)));

        Map<?, ?> error = assertInstanceOf(Map.class, result);
        assertEquals("Mouse MX Master ya alcanza el objetivo", error.get("error"));
        assertTrue(ok.isEmpty());
        assertEquals(1, failed.size());
        assertTrue(failed.get(0).startsWith("createRestockOrder: "));
    }

    @Test
    void unaListaNulaSeTrataComoVacia() {
        RestockTools t = tools(useCase(targets -> { received = targets; throw new RestockNotNeededException("vacía"); }));
        t.createRestockOrder(null);
        assertEquals(List.of(), received);
    }
}
