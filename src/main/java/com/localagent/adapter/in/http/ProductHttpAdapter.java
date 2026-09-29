package com.localagent.adapter.in.http;

import com.localagent.adapter.in.http.dto.response.ProductListResponse;
import com.localagent.application.dto.ProductResult;
import com.localagent.application.port.in.GetLowStockProductsUseCase;
import com.localagent.application.port.in.GetProductUseCase;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductHttpAdapter {

    private final GetProductUseCase getProduct;
    private final GetLowStockProductsUseCase getLowStock;

    public ProductHttpAdapter(GetProductUseCase getProduct, GetLowStockProductsUseCase getLowStock) {
        this.getProduct = getProduct;
        this.getLowStock = getLowStock;
    }

    @Operation(summary = "Listar todos los productos")
    @GetMapping
    public ProductListResponse list() {
        return new ProductListResponse(getProduct.listAll());
    }

    @Operation(summary = "Productos con stock crítico (stock < mínimo)")
    @GetMapping("/low-stock")
    public ProductListResponse lowStock() {
        return new ProductListResponse(getLowStock.getLowStockProducts());
    }

    @Operation(summary = "Consultar un producto por id")
    @GetMapping("/{id}")
    public ProductResult byId(@PathVariable long id) {
        return getProduct.byId(id);
    }
}
