package com.localagent.adapter.in.http;

import jakarta.validation.constraints.Positive;
import com.localagent.adapter.in.http.dto.response.ProductResponse;
import org.springframework.data.domain.Pageable;
import com.localagent.application.dto.PageQuery;
import com.localagent.adapter.in.http.dto.response.PageResponse;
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
