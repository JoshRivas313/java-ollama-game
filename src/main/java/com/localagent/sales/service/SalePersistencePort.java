package com.localagent.sales.service;

import com.localagent.sales.model.Sale;

import java.time.LocalDate;
import java.util.List;

public interface SalePersistencePort {

    List<Sale> findByDate(LocalDate date);
}
