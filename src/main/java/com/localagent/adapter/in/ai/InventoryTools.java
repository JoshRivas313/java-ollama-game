package com.localagent.adapter.in.ai;

import com.localagent.application.port.in.GetLowStockProductsUseCase;
import com.localagent.application.port.in.GetProductUseCase;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class InventoryTools {

    private final GetProductUseCase getProduct;
    private final GetLowStockProductsUseCase getLowStock;
    private final ToolRunner runner;

    InventoryTools(GetProductUseCase getProduct, GetLowStockProductsUseCase getLowStock, ToolRunner runner) {
        this.getProduct = getProduct;
        this.getLowStock = getLowStock;
        this.runner = runner;
    }

    @Tool(description = "Busca UN producto por su nombre (o parte del nombre) y devuelve su id, stock actual, "
            + "stock mínimo y precio. Úsala cuando el usuario pregunte por un producto concreto.")
    public Object getProductByName(@ToolParam(description = "Nombre o parte del nombre del producto") String name) {
        return runner.run("getProductByName", false, () -> getProduct.byName(name));
    }

    @Tool(description = "Devuelve todos los productos con stock crítico, es decir, con stock actual por debajo "
            + "del stock mínimo. Incluye id, nombre, stock y stock mínimo. No recibe parámetros.")
    public Object getLowStockProducts() {
        return runner.run("getLowStockProducts", false, getLowStock::getLowStockProducts);
    }
}
