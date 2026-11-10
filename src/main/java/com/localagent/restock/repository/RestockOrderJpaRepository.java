package com.localagent.restock.repository;

import com.localagent.restock.repository.RestockOrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RestockOrderJpaRepository extends JpaRepository<RestockOrderEntity, Long> {

}
