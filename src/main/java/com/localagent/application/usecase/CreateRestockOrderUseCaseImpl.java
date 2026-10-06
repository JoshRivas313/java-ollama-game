package com.localagent.application.usecase;

import com.localagent.application.config.RestockPolicy;
import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.dto.RestockTargetCommand;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.RestockOrderPersistencePort;
import com.localagent.domain.exception.InvalidQuantityException;
import com.localagent.domain.exception.ProductNotFoundException;
import com.localagent.domain.exception.RestockNotNeededException;
import com.localagent.domain.exception.RestockOrderException;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
    public RestockOrderResult createToTarget(List<RestockTargetCommand> targets) {
        List<RestockTargetCommand> wanted = targets == null ? List.of() : targets;
        if (wanted.size() > policy.maxItemsPerOrder()) {
            throw new RestockOrderException("Una orden admite como máximo %d productos y se enviaron %d"
                    .formatted(policy.maxItemsPerOrder(), wanted.size()));
        }

        List<RestockItemCommand> items = new ArrayList<>();
        List<String> alreadyThere = new ArrayList<>();
        for (RestockTargetCommand t : wanted) {
            Product product = products.findById(t.productId())
                    .orElseThrow(() -> ProductNotFoundException.withId(t.productId()));
            if (t.targetStock() < 1) {
                throw new InvalidQuantityException(
                        "El stock objetivo de '%s' debe ser al menos 1 y se recibió %d".formatted(product.getName(), t.targetStock()));
            }
            int needed = product.quantityNeeded(t.targetStock());
            if (needed == 0) {
                alreadyThere.add("%s (stock %d, objetivo %d)".formatted(product.getName(), product.getStock(), t.targetStock()));
            } else {
                items.add(new RestockItemCommand(t.productId(), needed));
            }
        }
        // Se rechaza la orden completa: así quien la pide ve qué no cuadró y puede reintentar sin esos productos.
        if (!alreadyThere.isEmpty()) {
            throw new RestockNotNeededException("Estos productos ya alcanzan el objetivo y no necesitan reposición: "
                    + String.join("; ", alreadyThere) + ". Pide la orden sin ellos; si ninguno necesita reposición, no se crea.");
        }
        return create(items);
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
