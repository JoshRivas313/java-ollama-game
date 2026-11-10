package com.localagent.restock.service;

import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.restock.model.RestockOrder;

import java.util.List;

public interface RestockOrderPersistencePort {

    RestockOrder save(RestockOrder order);

    /** De la más reciente a la más antigua. */
    PageResult<RestockOrder> findPage(PageQuery query);
}
