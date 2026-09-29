package com.localagent.adapter.out.persistence.restock;

import com.localagent.adapter.out.persistence.restock.mapper.RestockPersistenceMapper;
import com.localagent.application.port.out.RestockOrderPersistencePort;
import com.localagent.domain.model.RestockOrder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class RestockOrderPersistenceAdapter implements RestockOrderPersistencePort {

    private final RestockOrderJpaRepository repository;

    public RestockOrderPersistenceAdapter(RestockOrderJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public RestockOrder save(RestockOrder order) {
        return RestockPersistenceMapper.toDomain(repository.save(RestockPersistenceMapper.toEntity(order)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RestockOrder> findAll() {
        return repository.findAllByOrderByIdDesc().stream().map(RestockPersistenceMapper::toDomain).toList();
    }
}
