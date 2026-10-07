package com.localagent.adapter.out.persistence.restock;

import com.localagent.adapter.out.persistence.restock.entity.RestockOrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RestockOrderJpaRepository extends JpaRepository<RestockOrderEntity, Long> {

}
