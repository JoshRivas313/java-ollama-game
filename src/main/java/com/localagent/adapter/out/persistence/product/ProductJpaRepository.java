package com.localagent.adapter.out.persistence.product;

import com.localagent.adapter.out.persistence.product.entity.ProductEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProductJpaRepository extends JpaRepository<ProductEntity, Long> {

    List<ProductEntity> findTop10ByNameContainingIgnoreCaseOrderByIdAsc(String name);

    @Query("select p from ProductEntity p where p.stock < p.minimumStock order by p.id")
    List<ProductEntity> findLowStock();
}
