package com.localagent.application.port.out;

import com.localagent.domain.model.Sale;

import java.time.LocalDate;
import java.util.List;

public interface SalePersistencePort {

    List<Sale> findByDate(LocalDate date);
}
