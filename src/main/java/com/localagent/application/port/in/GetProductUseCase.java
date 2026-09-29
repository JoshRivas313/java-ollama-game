package com.localagent.application.port.in;

import com.localagent.application.dto.ProductResult;

import java.util.List;

public interface GetProductUseCase {

    ProductResult byId(long id);

    ProductResult byName(String name);

    List<ProductResult> listAll();
}
