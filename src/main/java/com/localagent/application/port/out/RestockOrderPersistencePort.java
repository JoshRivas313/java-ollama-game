package com.localagent.application.port.out;

import com.localagent.domain.model.RestockOrder;

import java.util.List;

public interface RestockOrderPersistencePort {

    RestockOrder save(RestockOrder order);

    List<RestockOrder> findAll();
}
