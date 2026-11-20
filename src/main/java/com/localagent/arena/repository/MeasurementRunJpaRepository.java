package com.localagent.arena.repository;

import com.localagent.arena.repository.entity.MeasurementRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MeasurementRunJpaRepository extends JpaRepository<MeasurementRunEntity, Long> {

    List<MeasurementRunEntity> findByBatchOrderByIdAsc(String batch);

    boolean existsByBatch(String batch);

    /** Cada medición que conserva detalle, con su procedencia: {@code [batch, source]}. */
    @Query("select r.batch, min(r.source) from MeasurementRunEntity r group by r.batch")
    List<Object[]> batchSources();
}
