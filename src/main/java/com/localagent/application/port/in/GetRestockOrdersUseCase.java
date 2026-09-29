package com.localagent.application.port.in;

import com.localagent.application.dto.RestockOrderResult;

import java.util.List;

public interface GetRestockOrdersUseCase {

    List<RestockOrderResult> getAll();
}
