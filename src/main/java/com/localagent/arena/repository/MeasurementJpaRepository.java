package com.localagent.arena.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MeasurementJpaRepository extends JpaRepository<MeasurementEntity, Long> {

    Optional<MeasurementEntity> findFirstByOrderByMeasuredAtDescIdDesc();

    List<MeasurementEntity> findByBatchOrderByIdAsc(String batch);
}
