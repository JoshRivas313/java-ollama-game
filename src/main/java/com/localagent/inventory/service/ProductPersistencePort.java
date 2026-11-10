package com.localagent.inventory.service;

import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.inventory.model.Product;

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
