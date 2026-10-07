package com.localagent.application.port.out;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.domain.model.Product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductPersistencePort {

    Optional<Product> findById(long id);

    /** Productos cuyo nombre contiene el texto (sin distinguir mayúsculas), por id y con un tope razonable. */
    List<Product> searchByName(String name);

    PageResult<Product> findPage(PageQuery query);

    List<Product> findAllById(Collection<Long> ids);

    List<Product> findLowStock();

    Product save(Product product);
}
