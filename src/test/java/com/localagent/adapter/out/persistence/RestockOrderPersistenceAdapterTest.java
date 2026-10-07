package com.localagent.adapter.out.persistence;

import com.localagent.adapter.out.persistence.product.ProductJpaRepository;
import com.localagent.adapter.out.persistence.product.entity.ProductEntity;
import com.localagent.adapter.out.persistence.restock.RestockOrderPersistenceAdapter;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.dto.PageResult;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;
import com.localagent.domain.valueobject.RestockStatus;
import com.localagent.support.SqlRecorder;
import com.localagent.support.SqliteJpaTest;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SqliteJpaTest
class RestockOrderPersistenceAdapterTest {

    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 10, 6, 10, 30);

    @Autowired RestockOrderPersistenceAdapter adapter;
    @Autowired ProductJpaRepository productRepository;
    @Autowired EntityManager em;

    /** Las claves foráneas están activas: los ítems solo pueden apuntar a productos que existen. */
    private long productA;
    private long productB;

    @BeforeEach
    void productosExistentes() {
        productA = productRepository.save(new ProductEntity(null, "Teclado", 3, 10, BigDecimal.TEN)).getId();
        productB = productRepository.save(new ProductEntity(null, "Mouse", 2, 8, BigDecimal.TEN)).getId();
    }

    private RestockOrder order(RestockOrderItem... items) {
        return RestockOrder.create(List.of(items), WHEN);
    }

    @Test
    void guardaLaOrdenConSusItemsEstadoYFecha() {
        RestockOrder saved = adapter.save(order(new RestockOrderItem(productA, 17), new RestockOrderItem(productB, 18)));

        assertNotNull(saved.getId());
        assertEquals(RestockStatus.CREATED, saved.getStatus());
        assertEquals(WHEN, saved.getCreatedAt());
        assertEquals(List.of(new RestockOrderItem(productA, 17), new RestockOrderItem(productB, 18)), saved.getItems());
    }

    @Test
    void lasOrdenesSeListanDeLaMasRecienteALaMasAntiguaConSusItems() {
        RestockOrder first = adapter.save(order(new RestockOrderItem(productA, 1)));
        RestockOrder second = adapter.save(order(new RestockOrderItem(productB, 2), new RestockOrderItem(productA, 3)));

        List<RestockOrder> all = adapter.findPage(new PageQuery(0, 100)).content();

        assertEquals(List.of(second.getId(), first.getId()), all.stream().map(RestockOrder::getId).toList());
        assertEquals(2, all.get(0).getItems().size());
        assertEquals(new RestockOrderItem(productA, 1), all.get(1).getItems().get(0));
    }

    // Auditoría (mejora): con @OneToMany unidireccional Hibernate insertaba cada ítem con order_id nulo y luego hacía un
    // UPDATE por ítem para escribir la clave foránea. Con la relación bidireccional el INSERT ya la lleva.
    @Test
    void guardarUnaOrdenEscribeLaClaveForaneaEnElInsertSinUpdates() {
        em.flush();
        SqlRecorder.STATEMENTS.clear();

        adapter.save(order(new RestockOrderItem(productA, 1), new RestockOrderItem(productB, 2)));
        em.flush();

        List<String> sql = SqlRecorder.STATEMENTS;
        assertEquals(2, sql.stream().filter(q -> q.startsWith("insert into restock_order_items")).count(), sql.toString());
        assertTrue(sql.stream().filter(q -> q.startsWith("insert into restock_order_items")).allMatch(q -> q.contains("order_id")),
                "el INSERT del ítem incluye la clave foránea: " + sql);
        assertTrue(sql.stream().noneMatch(q -> q.startsWith("update")), "no debe haber UPDATE: " + sql);
    }

    // Hallazgo N+1 de la auditoría: con los ítems EAGER, listar N órdenes hacía 1 + N consultas.
    @Test
    void listarVariasOrdenesNoHaceUnaConsultaPorOrden() {
        for (int i = 1; i <= 8; i++) {
            adapter.save(order(new RestockOrderItem(productA, i), new RestockOrderItem(productB, i)));
        }
        em.flush();
        em.clear();
        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        List<RestockOrder> all = adapter.findPage(new PageQuery(0, 100)).content();

        assertEquals(8, all.size());
        assertTrue(all.stream().allMatch(o -> o.getItems().size() == 2));
        assertTrue(stats.getPrepareStatementCount() <= 3,
                "8 órdenes deben cargarse con a lo sumo 3 sentencias y se hicieron " + stats.getPrepareStatementCount());
    }

    @Test
    void paginaDeLaMasRecienteALaMasAntiguaConElTotalYSusItems() {
        for (int i = 1; i <= 5; i++) {
            adapter.save(order(new RestockOrderItem(productA, i), new RestockOrderItem(productB, i)));
        }
        em.flush();
        em.clear();

        PageResult<RestockOrder> first = adapter.findPage(new PageQuery(0, 2));
        assertEquals(2, first.content().size());
        assertEquals(5, first.totalElements());
        assertEquals(3, first.totalPages());
        assertTrue(first.content().get(0).getId() > first.content().get(1).getId(), "la más reciente primero");
        assertTrue(first.content().stream().allMatch(o -> o.getItems().size() == 2));

        PageResult<RestockOrder> last = adapter.findPage(new PageQuery(2, 2));
        assertEquals(1, last.content().size());
        assertTrue(last.last());
    }

    @Test
    void sinOrdenesDevuelveUnaListaVacia() {
        assertTrue(adapter.findPage(new PageQuery(0, 100)).content().isEmpty());
    }
}
