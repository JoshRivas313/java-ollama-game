package com.localagent.application.usecase;

import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

final class RestockOrderMapper {

    private static final Logger log = LoggerFactory.getLogger(RestockOrderMapper.class);

    private RestockOrderMapper() {
    }

    /** Productos por id: lo usan la creación de órdenes y este mapeo. */
    static Map<Long, Product> indexById(Collection<Product> products) {
        return products.stream().collect(Collectors.toMap(Product::getId, Function.identity()));
    }

    /** Para quien ya cargó los productos (la creación de una orden): no vuelve a consultarlos. */
    static RestockOrderResult toResult(RestockOrder order, Map<Long, Product> byId) {
        List<RestockOrderResult.Item> items = new ArrayList<>(order.getItems().size());
        for (RestockOrderItem item : order.getItems()) {
            items.add(toItem(order, item, byId));   // un bucle: aquí hay que registrar un aviso, y eso no va dentro de un map
        }
        return new RestockOrderResult(order.getId(), order.getStatus().name(), order.getCreatedAt(), items);
    }

    /**
     * Resuelve los nombres de producto de todas las órdenes con UNA consulta (antes era una por ítem: con N órdenes
     * de M ítems, N x M consultas).
     */
    static List<RestockOrderResult> toResults(List<RestockOrder> orders, ProductPersistencePort products) {
        Set<Long> ids = orders.stream().flatMap(o -> o.getItems().stream()).map(RestockOrderItem::productId)
                .collect(Collectors.toSet());
        Map<Long, Product> byId = ids.isEmpty() ? Map.of() : indexById(products.findAllById(ids));
        return toResults(orders, byId);
    }

    static List<RestockOrderResult> toResults(List<RestockOrder> orders, Map<Long, Product> byId) {
        return orders.stream().map(order -> toResult(order, byId)).toList();
    }

    private static RestockOrderResult.Item toItem(RestockOrder order, RestockOrderItem item, Map<Long, Product> byId) {
        Product p = byId.get(item.productId());
        if (p == null) {
            // Con las claves foráneas activas no debería ocurrir; en una base anterior a ellas sí puede.
            log.warn("La orden {} referencia el producto {}, que no existe", order.getId(), item.productId());
        }
        return new RestockOrderResult.Item(item.productId(), p == null ? "desconocido" : p.getName(),
                p == null ? 0 : p.getStock(), item.quantity());
    }
}
