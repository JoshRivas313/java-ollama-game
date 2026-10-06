package com.localagent.application.usecase;

import com.localagent.application.config.RestockPolicy;
import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.RestockOrderPersistencePort;
import com.localagent.domain.exception.InvalidQuantityException;
import com.localagent.domain.exception.ProductNotFoundException;
import com.localagent.domain.exception.RestockOrderException;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

public class CreateRestockOrderUseCaseImpl implements CreateRestockOrderUseCase {

    private final RestockOrderPersistencePort orders;
    private final ProductPersistencePort products;
    private final Clock clock;
    private final RestockPolicy policy;

    public CreateRestockOrderUseCaseImpl(RestockOrderPersistencePort orders, ProductPersistencePort products,
                                         Clock clock, RestockPolicy policy) {
        this.orders = orders;
        this.products = products;
        this.clock = clock;
        this.policy = policy;
    }

    @Override
    public RestockOrderResult create(List<RestockItemCommand> items) {
        List<RestockItemCommand> commands = items == null ? List.of() : items;
        if (commands.size() > policy.maxItemsPerOrder()) {
            throw new RestockOrderException("Una orden admite como máximo %d productos y se enviaron %d"
                    .formatted(policy.maxItemsPerOrder(), commands.size()));
        }

        // Falla antes de guardar nada si algún producto no existe o alguna cantidad excede el límite.
        List<RestockOrderItem> domainItems = commands.stream()
                .map(i -> {
                    Product product = products.findById(i.productId())
                            .orElseThrow(() -> ProductNotFoundException.withId(i.productId()));
                    if (i.quantity() > policy.maxQuantityPerItem()) {
                        throw new InvalidQuantityException(
                                "No se pueden pedir %d unidades de '%s': el máximo por producto en una orden es %d"
                                        .formatted(i.quantity(), product.getName(), policy.maxQuantityPerItem()));
                    }
                    return new RestockOrderItem(i.productId(), i.quantity());
                })
                .toList();

        RestockOrder saved = orders.save(RestockOrder.create(domainItems, LocalDateTime.now(clock)));
        return RestockOrderMapper.toResult(saved, products);
    }
}
