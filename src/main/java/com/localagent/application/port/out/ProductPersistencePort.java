package com.localagent.application.port.out;

import com.localagent.domain.model.Product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductPersistencePort {

    Optional<Product> findById(long id);

    Optional<Product> findByName(String name);

    List<Product> findAll();

    List<Product> findAllById(Collection<Long> ids);

    List<Product> findLowStock();

    Product save(Product product);
}
