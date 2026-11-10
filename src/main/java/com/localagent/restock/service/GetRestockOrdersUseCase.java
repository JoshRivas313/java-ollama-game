package com.localagent.restock.service;

import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;

import java.util.List;

public interface GetRestockOrdersUseCase {

    PageResult<RestockOrderResult> getPage(PageQuery query);
}
