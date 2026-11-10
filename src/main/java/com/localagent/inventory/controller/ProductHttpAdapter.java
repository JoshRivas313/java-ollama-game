package com.localagent.inventory.controller;

import jakarta.validation.constraints.Positive;
import com.localagent.inventory.controller.dto.ProductResponse;
import org.springframework.data.domain.Pageable;
import com.localagent.common.service.PageQuery;
import com.localagent.common.controller.dto.PageResponse;
import com.localagent.inventory.controller.dto.ProductListResponse;
import com.localagent.inventory.service.ProductResult;
import com.localagent.inventory.service.GetLowStockProductsUseCase;
import com.localagent.inventory.service.GetProductUseCase;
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

    @Operation(summary = "Listar productos (paginado)", description = "Parámetros: ?page=0&size=20. El tamaño máximo es 100.")
    @GetMapping
    public PageResponse<ProductResponse> list(Pageable pageable) {
        return PageResponse.from(getProduct.getPage(new PageQuery(pageable.getPageNumber(), pageable.getPageSize())),
                ProductResponse::from);
    }

    @Operation(summary = "Productos con stock crítico (stock < mínimo)")
    @GetMapping("/low-stock")
    public ProductListResponse lowStock() {
        return new ProductListResponse(getLowStock.getLowStockProducts().stream().map(ProductResponse::from).toList());
    }

    @Operation(summary = "Consultar un producto por id")
    @GetMapping("/{id}")
    public ProductResponse byId(@PathVariable @Positive long id) {
        return ProductResponse.from(getProduct.byId(id));
    }
}
