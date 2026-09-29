package com.localagent.adapter.out.persistence.sale;

import com.localagent.adapter.out.persistence.sale.entity.SaleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface SaleJpaRepository extends JpaRepository<SaleEntity, Long> {

    List<SaleEntity> findByDate(LocalDate date);
}
