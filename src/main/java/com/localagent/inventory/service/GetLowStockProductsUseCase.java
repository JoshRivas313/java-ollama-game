package com.localagent.inventory.service;


import java.util.List;

public interface GetLowStockProductsUseCase {

    List<ProductResult> getLowStockProducts();
}
