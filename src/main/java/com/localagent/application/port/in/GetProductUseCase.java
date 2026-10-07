package com.localagent.application.port.in;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.dto.ProductResult;

import java.util.List;

public interface GetProductUseCase {

    ProductResult byId(long id);

    /**
     * Todos los productos cuyo nombre coincide con el texto. Si el nombre es ambiguo devuelve varios, para que
     * quien consulta lo vea en lugar de recibir uno elegido en silencio. Lanza ProductNotFoundException si no hay ninguno.
     */
    List<ProductResult> searchByName(String name);

    PageResult<ProductResult> getPage(PageQuery query);
}
