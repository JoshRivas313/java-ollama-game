package com.localagent.adapter.out.persistence.sale;

import com.localagent.adapter.out.persistence.sale.mapper.SalePersistenceMapper;
import com.localagent.application.port.out.SalePersistencePort;
import com.localagent.domain.model.Sale;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class SalePersistenceAdapter implements SalePersistencePort {

    private final SaleJpaRepository repository;

    public SalePersistenceAdapter(SaleJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Sale> findByDate(LocalDate date) {
        return repository.findByDate(date).stream().map(SalePersistenceMapper::toDomain).toList();
    }
}
