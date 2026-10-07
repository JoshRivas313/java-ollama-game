package com.localagent.application.port.out;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.domain.model.RestockOrder;

import java.util.List;

public interface RestockOrderPersistencePort {

    RestockOrder save(RestockOrder order);

    /** De la más reciente a la más antigua. */
    PageResult<RestockOrder> findPage(PageQuery query);
}
