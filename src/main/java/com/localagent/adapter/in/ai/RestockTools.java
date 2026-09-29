package com.localagent.adapter.in.ai;

import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RestockTools {

    /** Ítem tal como lo envía el modelo. */
    public record RestockItem(
            @ToolParam(description = "Id numérico del producto") long productId,
            @ToolParam(description = "Unidades a reponer (entero mayor a 0), no el stock final") int quantity) {
    }

    private final CreateRestockOrderUseCase createRestockOrder;
    private final ToolRunner runner;

    RestockTools(CreateRestockOrderUseCase createRestockOrder, ToolRunner runner) {
        this.createRestockOrder = createRestockOrder;
        this.runner = runner;
    }

    @Tool(description = "Crea UNA orden de reposición con uno o varios productos. Esta acción MODIFICA la base "
            + "de datos: úsala solo cuando el usuario pida explícitamente reponer o crear una orden. "
            + "Cada ítem indica el productId y la cantidad de unidades a pedir.")
    public Object createRestockOrder(
            @ToolParam(description = "Lista de productos y cantidades a reponer") List<RestockItem> items) {
        return runner.run("createRestockOrder", () -> createRestockOrder.create(
                (items == null ? List.<RestockItem>of() : items).stream()
                        .map(i -> new RestockItemCommand(i.productId(), i.quantity()))
                        .toList()));
    }
}
