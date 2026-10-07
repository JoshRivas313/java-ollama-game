package com.localagent.application.port.out;

import com.localagent.domain.model.Product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductPersistencePort {

    Optional<Product> findById(long id);

    /** Productos cuyo nombre contiene el texto (sin distinguir mayúsculas), por id y con un tope razonable. */
    List<Product> searchByName(String name);

    List<Product> findAll();

    List<Product> findAllById(Collection<Long> ids);

    List<Product> findLowStock();

    Product save(Product product);
}
