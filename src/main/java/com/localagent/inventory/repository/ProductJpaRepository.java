package com.localagent.inventory.repository;

import com.localagent.inventory.repository.ProductEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProductJpaRepository extends JpaRepository<ProductEntity, Long> {

    List<ProductEntity> findTop10ByNameContainingIgnoreCaseOrderByIdAsc(String name);

    @Query("select p from ProductEntity p where p.stock < p.minimumStock order by p.id")
    List<ProductEntity> findLowStock();
}
