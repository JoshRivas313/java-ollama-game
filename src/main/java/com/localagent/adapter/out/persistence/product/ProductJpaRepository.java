package com.localagent.adapter.out.persistence.product;

import com.localagent.adapter.out.persistence.product.entity.ProductEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ProductJpaRepository extends JpaRepository<ProductEntity, Long> {

    Optional<ProductEntity> findFirstByNameContainingIgnoreCaseOrderByIdAsc(String name);

    @Query("select p from ProductEntity p where p.stock < p.minimumStock order by p.id")
    List<ProductEntity> findLowStock();
}
