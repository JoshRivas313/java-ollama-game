package com.localagent.application.usecase;

import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.RestockOrderPersistencePort;
import com.localagent.domain.exception.ProductNotFoundException;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

public class CreateRestockOrderUseCaseImpl implements CreateRestockOrderUseCase {

    private final RestockOrderPersistencePort orders;
    private final ProductPersistencePort products;
    private final Clock clock;

    public CreateRestockOrderUseCaseImpl(RestockOrderPersistencePort orders, ProductPersistencePort products,
                                         Clock clock) {
        this.orders = orders;
        this.products = products;
        this.clock = clock;
    }

    @Override
    public RestockOrderResult create(List<RestockItemCommand> items) {
        List<RestockItemCommand> commands = items == null ? List.of() : items;

        // Falla antes de guardar nada si algún producto no existe.
        List<RestockOrderItem> domainItems = commands.stream()
                .map(i -> {
                    products.findById(i.productId())
                            .orElseThrow(() -> ProductNotFoundException.withId(i.productId()));
                    return new RestockOrderItem(i.productId(), i.quantity());
                })
                .toList();

        RestockOrder saved = orders.save(RestockOrder.create(domainItems, LocalDateTime.now(clock)));
        return RestockOrderMapper.toResult(saved, products);
    }
}
