package com.localagent.adapter.out.persistence;

import com.localagent.adapter.out.persistence.restock.RestockOrderPersistenceAdapter;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;
import com.localagent.domain.valueobject.RestockStatus;
import com.localagent.support.SqliteJpaTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SqliteJpaTest
class RestockOrderPersistenceAdapterTest {

    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 10, 6, 10, 30);

    @Autowired RestockOrderPersistenceAdapter adapter;

    private RestockOrder order(RestockOrderItem... items) {
        return RestockOrder.create(List.of(items), WHEN);
    }

    @Test
    void guardaLaOrdenConSusItemsEstadoYFecha() {
        RestockOrder saved = adapter.save(order(new RestockOrderItem(2, 17), new RestockOrderItem(3, 18)));

        assertNotNull(saved.getId());
        assertEquals(RestockStatus.CREATED, saved.getStatus());
        assertEquals(WHEN, saved.getCreatedAt());
        assertEquals(List.of(new RestockOrderItem(2, 17), new RestockOrderItem(3, 18)), saved.getItems());
    }

    @Test
    void lasOrdenesSeListanDeLaMasRecienteALaMasAntiguaConSusItems() {
        RestockOrder first = adapter.save(order(new RestockOrderItem(2, 1)));
        RestockOrder second = adapter.save(order(new RestockOrderItem(3, 2), new RestockOrderItem(6, 3)));

        List<RestockOrder> all = adapter.findAll();

        assertEquals(List.of(second.getId(), first.getId()), all.stream().map(RestockOrder::getId).toList());
        assertEquals(2, all.get(0).getItems().size());
        assertEquals(new RestockOrderItem(2, 1), all.get(1).getItems().get(0));
    }

    @Test
    void sinOrdenesDevuelveUnaListaVacia() {
        assertTrue(adapter.findAll().isEmpty());
    }
}
