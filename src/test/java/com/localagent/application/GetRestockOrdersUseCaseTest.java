package com.localagent.application;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.RestockOrderPersistencePort;
import com.localagent.application.usecase.GetRestockOrdersUseCaseImpl;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;
import com.localagent.domain.valueobject.RestockStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Listar órdenes resuelve los nombres de producto con UNA consulta, no una por ítem (hallazgo N+1 de la auditoría). */
class GetRestockOrdersUseCaseTest {

    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 10, 6, 10, 30);

    private final List<String> productCalls = new ArrayList<>();

    private final ProductPersistencePort products = new ProductPersistencePort() {
        public Optional<Product> findById(long id) { productCalls.add("findById(" + id + ")"); return Optional.empty(); }
        public List<Product> searchByName(String name) { return List.of(); }
        public PageResult<Product> findPage(PageQuery q) { return new PageResult<>(List.of(), 0, 10, 0); }
        public List<Product> findAllById(Collection<Long> ids) {
            productCalls.add("findAllById(" + ids.size() + ")");
            return List.of(new Product(2L, "Teclado Logitech", 3, 10, BigDecimal.TEN),
                    new Product(3L, "Mouse MX Master", 2, 8, BigDecimal.TEN));
        }
        public List<Product> findLowStock() { return List.of(); }
        public Product save(Product product) { return product; }
    };

    private static RestockOrder order(long id, RestockOrderItem... items) {
        return new RestockOrder(id, RestockStatus.CREATED, WHEN, List.of(items));
    }

    @Test
    void variasOrdenesConVariosItemsHacenUnaSolaConsultaDeProductos() {
        RestockOrderPersistencePort orders = new RestockOrderPersistencePort() {
            public RestockOrder save(RestockOrder o) { return o; }
            public PageResult<RestockOrder> findPage(PageQuery q) {
                return new PageResult<>(List.of(order(3, new RestockOrderItem(2, 5), new RestockOrderItem(3, 6)),
                        order(2, new RestockOrderItem(2, 1), new RestockOrderItem(3, 2)),
                        order(1, new RestockOrderItem(2, 9))), 0, 20, 3);
            }
        };

        List<RestockOrderResult> result = new GetRestockOrdersUseCaseImpl(orders, products).getPage(new PageQuery(0, 20)).content();

        assertEquals(List.of("findAllById(2)"), productCalls, "una consulta para todos los productos, sin findById por ítem");
        assertEquals(3, result.size());
        assertEquals("Teclado Logitech", result.get(0).items().get(0).productName());
        assertEquals("Mouse MX Master", result.get(1).items().get(1).productName());
        assertEquals(9, result.get(2).items().get(0).requestedQuantity());
    }

    @Test
    void sinOrdenesNoConsultaProductos() {
        RestockOrderPersistencePort orders = new RestockOrderPersistencePort() {
            public RestockOrder save(RestockOrder o) { return o; }
            public PageResult<RestockOrder> findPage(PageQuery q) { return new PageResult<>(List.of(), 0, 20, 0); }
        };

        assertEquals(List.of(), new GetRestockOrdersUseCaseImpl(orders, products).getPage(new PageQuery(0, 20)).content());
        assertEquals(List.of(), productCalls);
    }
}
