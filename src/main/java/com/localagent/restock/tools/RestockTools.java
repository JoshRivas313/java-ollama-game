package com.localagent.restock.tools;

import com.localagent.agent.tools.ToolRunner;

import com.localagent.restock.service.RestockTargetCommand;
import com.localagent.restock.service.CreateRestockOrderUseCase;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RestockTools {

    /** Ítem tal como lo envía el modelo: el producto y el stock al que quiere llegar (no la cantidad a pedir). */
    public record RestockItem(
            @ToolParam(description = "Id numérico del producto") long productId,
            @ToolParam(description = "Stock objetivo: las unidades totales que debe tener el producto, por ejemplo 20") int targetStock) {
    }

    private final CreateRestockOrderUseCase createRestockOrder;
    private final ToolRunner runner;

    RestockTools(CreateRestockOrderUseCase createRestockOrder, ToolRunner runner) {
        this.createRestockOrder = createRestockOrder;
        this.runner = runner;
    }

    @Tool(description = "Crea UNA orden de reposición que lleva cada producto hasta un stock objetivo. Esta acción "
            + "MODIFICA la base de datos: úsala solo cuando el usuario pida explícitamente reponer o crear una orden. "
            + "Por cada producto indica su productId y el stock objetivo (targetStock). NO calcules cantidades: el "
            + "servidor calcula cuántas unidades pedir (objetivo menos stock actual). Los productos que ya alcanzan el "
            + "objetivo se omiten y se listan en 'skipped'; si ninguno necesita reposición, responde con un error y "
            + "no crea la orden.")
    public Object createRestockOrder(
            @ToolParam(description = "Productos a reponer, cada uno con su stock objetivo") List<RestockItem> items) {
        return runner.run("createRestockOrder", true, () -> createRestockOrder.createToTarget(
                (items == null ? List.<RestockItem>of() : items).stream()
                        .map(i -> new RestockTargetCommand(i.productId(), i.targetStock()))
                        .toList()));
    }
}
