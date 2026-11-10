package com.localagent.sales.repository;

import com.localagent.sales.repository.SalePersistenceMapper;
import com.localagent.sales.service.SalePersistencePort;
import com.localagent.sales.model.Sale;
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
