package com.localagent.sales.repository;

import com.localagent.sales.repository.SaleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface SaleJpaRepository extends JpaRepository<SaleEntity, Long> {

    List<SaleEntity> findByDate(LocalDate date);
}
