package com.localagent.inventory.repository;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Page;
import com.localagent.inventory.repository.ProductEntity;
import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.inventory.repository.ProductPersistenceMapper;
import com.localagent.inventory.service.ProductPersistencePort;
import com.localagent.inventory.model.Product;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Component
public class ProductPersistenceAdapter implements ProductPersistencePort {

    private final ProductJpaRepository repository;

    public ProductPersistenceAdapter(ProductJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Product> findById(long id) {
        return repository.findById(id).map(ProductPersistenceMapper::toDomain);
    }

    @Override
    public List<Product> searchByName(String name) {
        if (name == null || name.isBlank()) {
            return List.of();
        }
        return repository.findTop10ByNameContainingIgnoreCaseOrderByIdAsc(name.trim()).stream()
                .map(ProductPersistenceMapper::toDomain).toList();
    }

    @Override
    public PageResult<Product> findPage(PageQuery query) {
        Page<ProductEntity> page = repository.findAll(PageRequest.of(query.page(), query.size(), Sort.by("id")));
        return new PageResult<>(page.getContent().stream().map(ProductPersistenceMapper::toDomain).toList(), query.page(),
                query.size(), page.getTotalElements());
    }

    @Override
    public List<Product> findAllById(Collection<Long> ids) {
        return repository.findAllById(ids).stream().map(ProductPersistenceMapper::toDomain).toList();
    }

    @Override
    public List<Product> findLowStock() {
        return repository.findLowStock().stream().map(ProductPersistenceMapper::toDomain).toList();
    }

    @Override
    public Product save(Product product) {
        return ProductPersistenceMapper.toDomain(repository.save(ProductPersistenceMapper.toEntity(product)));
    }
}
