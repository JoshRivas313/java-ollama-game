package com.localagent.application.port.in;

import com.localagent.application.dto.ProductResult;

import java.util.List;

public interface GetLowStockProductsUseCase {

    List<ProductResult> getLowStockProducts();
}
