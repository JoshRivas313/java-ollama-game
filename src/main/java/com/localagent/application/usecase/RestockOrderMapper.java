package com.localagent.application.usecase;

import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.RestockOrder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

final class RestockOrderMapper {

    private static final Logger log = LoggerFactory.getLogger(RestockOrderMapper.class);

    private RestockOrderMapper() {
    }

    /** Para quien ya cargó los productos (la creación de una orden): no vuelve a consultarlos. */
    static RestockOrderResult toResult(RestockOrder order, Map<Long, Product> byId) {
        return toResults(List.of(order), byId).get(0);
    }

    /**
     * Resuelve los nombres de producto de todas las órdenes con UNA consulta (antes era una por ítem: con N órdenes
     * de M ítems, N x M consultas).
     */
    static List<RestockOrderResult> toResults(List<RestockOrder> orders, ProductPersistencePort products) {
        Set<Long> ids = orders.stream().flatMap(o -> o.getItems().stream()).map(i -> i.productId())
                .collect(Collectors.toSet());
        Map<Long, Product> byId = ids.isEmpty() ? Map.of()
                : products.findAllById(ids).stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        return toResults(orders, byId);
    }

    static List<RestockOrderResult> toResults(List<RestockOrder> orders, Map<Long, Product> byId) {
        return orders.stream().map(order -> {
            List<RestockOrderResult.Item> items = order.getItems().stream().map(i -> {
                Product p = byId.get(i.productId());
                if (p == null) {
                    // Con las claves foráneas activas no debería ocurrir; en una base anterior a ellas sí puede.
                    log.warn("La orden {} referencia el producto {}, que no existe", order.getId(), i.productId());
                }
                return new RestockOrderResult.Item(i.productId(), p == null ? "desconocido" : p.getName(),
                        p == null ? 0 : p.getStock(), i.quantity());
            }).toList();
            return new RestockOrderResult(order.getId(), order.getStatus().name(), order.getCreatedAt(), items);
        }).toList();
    }
}
