package com.localagent.inventory.service;

import com.localagent.inventory.service.ProductResult;

import java.util.List;

public interface GetLowStockProductsUseCase {

    List<ProductResult> getLowStockProducts();
}
