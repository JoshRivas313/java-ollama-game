package com.localagent.adapter.out.persistence.product;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Page;
import com.localagent.adapter.out.persistence.product.entity.ProductEntity;
import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.adapter.out.persistence.product.mapper.ProductPersistenceMapper;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.domain.model.Product;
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
