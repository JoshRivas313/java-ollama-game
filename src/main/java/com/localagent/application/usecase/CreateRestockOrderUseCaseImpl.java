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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
        ensureWithinItemLimit(commands.size());
        Map<Long, Product> byId = loadProducts(commands.stream().map(RestockItemCommand::productId).toList());
        return place(commands, byId);
    }

    @Override
    public RestockOrderResult createToTarget(List<RestockTargetCommand> targets) {
        List<RestockTargetCommand> wanted = targets == null ? List.of() : targets;
        ensureWithinItemLimit(wanted.size());
        Map<Long, Product> byId = loadProducts(wanted.stream().map(RestockTargetCommand::productId).toList());

        List<RestockItemCommand> items = new ArrayList<>();
        List<RestockOrderResult.Skipped> skipped = new ArrayList<>();
        for (RestockTargetCommand t : wanted) {
            Product product = byId.get(t.productId());
            if (t.targetStock() < 1) {
                throw new InvalidQuantityException("El stock objetivo de '%s' debe ser al menos 1 y se recibió %d"
                        .formatted(product.getName(), t.targetStock()));
            }
            int needed = product.quantityNeeded(t.targetStock());
            if (needed == 0) {
                skipped.add(new RestockOrderResult.Skipped(product.getId(), product.getName(), product.getStock(), t.targetStock()));
            } else {
                items.add(new RestockItemCommand(t.productId(), needed));
            }
        }
        // Los que ya alcanzan el objetivo no entran en la orden y se informan; solo si ninguno necesita reposición no
        // hay nada que crear.
        if (items.isEmpty() && !skipped.isEmpty()) {
            throw new RestockNotNeededException("Ningún producto necesita reposición, ya alcanzan el objetivo: "
                    + skipped.stream().map(s -> "%s (stock %d, objetivo %d)".formatted(s.productName(), s.currentStock(), s.targetStock()))
                    .collect(Collectors.joining("; ")) + ". No se creó ninguna orden.");
        }
        return place(items, byId).withSkipped(skipped);
    }

    /** Valida cada ítem contra los límites y guarda la orden. Falla antes de guardar nada. */
    private RestockOrderResult place(List<RestockItemCommand> commands, Map<Long, Product> byId) {
        // Un bucle: validar y lanzar una excepción no es una transformación, y dentro de un map se leería como si lo fuera.
        List<RestockOrderItem> domainItems = new ArrayList<>(commands.size());
        for (RestockItemCommand i : commands) {
            if (i.quantity() > policy.maxQuantityPerItem()) {
                throw new InvalidQuantityException(
                        "No se pueden pedir %d unidades de '%s': el máximo por producto en una orden es %d"
                                .formatted(i.quantity(), byId.get(i.productId()).getName(), policy.maxQuantityPerItem()));
            }
            domainItems.add(new RestockOrderItem(i.productId(), i.quantity()));
        }

        RestockOrder saved = orders.save(RestockOrder.create(domainItems, LocalDateTime.now(clock)));
        return RestockOrderMapper.toResult(saved, byId);
    }

    private void ensureWithinItemLimit(int count) {
        if (count > policy.maxItemsPerOrder()) {
            throw new RestockOrderException("Una orden admite como máximo %d productos y se enviaron %d"
                    .formatted(policy.maxItemsPerOrder(), count));
        }
    }

    /** Una sola consulta para todos los productos de la orden; falla con el primero que no exista. */
    private Map<Long, Product> loadProducts(List<Long> ids) {
        Map<Long, Product> byId = ids.isEmpty() ? Map.of()
                : RestockOrderMapper.indexById(products.findAllById(new LinkedHashSet<>(ids)));
        for (Long id : ids) {
            if (!byId.containsKey(id)) {
                throw ProductNotFoundException.withId(id);
            }
        }
        return byId;
    }
}
