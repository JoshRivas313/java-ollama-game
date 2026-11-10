package com.localagent.restock.repository;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Page;
import com.localagent.restock.repository.RestockOrderEntity;
import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.restock.repository.RestockPersistenceMapper;
import com.localagent.restock.service.RestockOrderPersistencePort;
import com.localagent.restock.model.RestockOrder;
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
    public PageResult<RestockOrder> findPage(PageQuery query) {
        Page<RestockOrderEntity> page = repository.findAll(
                PageRequest.of(query.page(), query.size(), Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(page.getContent().stream().map(RestockPersistenceMapper::toDomain).toList(), query.page(),
                query.size(), page.getTotalElements());
    }
}
