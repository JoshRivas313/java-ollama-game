package com.localagent.application.port.in;

import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.dto.RestockOrderResult;

import java.util.List;

public interface CreateRestockOrderUseCase {

    RestockOrderResult create(List<RestockItemCommand> items);
}
