package com.localagent.application.port.in;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.dto.RestockOrderResult;

import java.util.List;

public interface GetRestockOrdersUseCase {

    PageResult<RestockOrderResult> getPage(PageQuery query);
}
