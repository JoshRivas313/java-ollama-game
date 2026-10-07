package com.localagent.application;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.config.RestockPolicy;
import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.dto.RestockTargetCommand;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.RestockOrderPersistencePort;
import com.localagent.application.usecase.CreateRestockOrderUseCaseImpl;
import com.localagent.domain.exception.InvalidQuantityException;
import com.localagent.domain.exception.ProductNotFoundException;
import com.localagent.domain.exception.RestockNotNeededException;
import com.localagent.domain.exception.RestockOrderException;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.RestockOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateRestockOrderUseCaseTest {

    private final List<RestockOrder> savedOrders = new ArrayList<>();
    private final List<String> productQueries = new ArrayList<>();
    private CreateRestockOrderUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        Product keyboard = new Product(4L, "Teclado Logitech", 3, 10, new BigDecimal("180"));
        Product mouse = new Product(5L, "Mouse MX Master", 20, 8, new BigDecimal("450"));   // ya por encima de 20
        List<Product> catalog = List.of(keyboard, mouse);
        ProductPersistencePort products = new ProductPersistencePort() {
            public Optional<Product> findById(long id) { productQueries.add("findById(" + id + ")"); return id == 4 ? Optional.of(keyboard) : Optional.empty(); }
            public List<Product> searchByName(String name) { return List.of(); }
            public PageResult<Product> findPage(PageQuery q) { return new PageResult<>(List.of(keyboard), 0, 10, 1); }
            public List<Product> findAllById(Collection<Long> ids) { productQueries.add("findAllById(" + ids + ")"); return catalog.stream().filter(p -> ids.contains(p.getId())).toList(); }
            public List<Product> findLowStock() { return List.of(keyboard); }
            public Product save(Product product) { return product; }
        };
        RestockOrderPersistencePort orders = new RestockOrderPersistencePort() {
            public RestockOrder save(RestockOrder o) {
                RestockOrder withId = new RestockOrder(12L, o.getStatus(), o.getCreatedAt(), o.getItems());
                savedOrders.add(withId);
                return withId;
            }
            public PageResult<RestockOrder> findPage(PageQuery q) { return new PageResult<>(savedOrders, 0, 10, savedOrders.size()); }
        };
        Clock clock = Clock.fixed(Instant.parse("2026-09-29T10:30:00Z"), ZoneOffset.UTC);
        useCase = new CreateRestockOrderUseCaseImpl(orders, products, clock, new RestockPolicy(100, 3));
    }

    // Auditoría (mejora): antes era un findById por producto y otra consulta más para armar la respuesta.
    @Test
    void cadaOperacionConsultaLosProductosUnaSolaVez() {
        useCase.createToTarget(List.of(new RestockTargetCommand(4, 20)));
        assertEquals(List.of("findAllById([4])"), productQueries);

        productQueries.clear();
        useCase.create(List.of(new RestockItemCommand(4, 5)));
        assertEquals(List.of("findAllById([4])"), productQueries);
    }

    @Test
    void unProductoRepetidoEnLaPeticionSeConsultaUnaVezYLaOrdenLoRechaza() {
        assertThrows(RestockOrderException.class,
                () -> useCase.create(List.of(new RestockItemCommand(4, 1), new RestockItemCommand(4, 2))));
        assertEquals(List.of("findAllById([4])"), productQueries);
        assertTrue(savedOrders.isEmpty());
    }

    @Test
    void elServidorCalculaLaCantidadHastaElObjetivo() {
        RestockOrderResult r = useCase.createToTarget(List.of(new RestockTargetCommand(4, 20)));
        assertEquals(17, r.items().get(0).requestedQuantity());   // 20 - stock actual (3)
        assertEquals("CREATED", r.status());
    }

    @Test
    void noCreaOrdenSiElUnicoProductoYaAlcanzaElObjetivo() {
        // stock 3: objetivo 3 y objetivo 2 no necesitan reposición
        RestockNotNeededException e = assertThrows(RestockNotNeededException.class,
                () -> useCase.createToTarget(List.of(new RestockTargetCommand(4, 3))));
        assertTrue(e.getMessage().contains("Teclado Logitech") && e.getMessage().contains("stock 3"), e.getMessage());
        assertThrows(RestockNotNeededException.class, () -> useCase.createToTarget(List.of(new RestockTargetCommand(4, 2))));
        assertTrue(savedOrders.isEmpty());
    }

    @Test
    void laOrdenOmiteLosProductosQueYaAlcanzanElObjetivoYLosInforma() {
        RestockOrderResult r = useCase.createToTarget(List.of(new RestockTargetCommand(4, 20), new RestockTargetCommand(5, 20)));

        assertEquals(1, r.items().size(), "solo el teclado necesita reposición");
        assertEquals("Teclado Logitech", r.items().get(0).productName());
        assertEquals(17, r.items().get(0).requestedQuantity());
        assertEquals(List.of(new RestockOrderResult.Skipped(5, "Mouse MX Master", 20, 20)), r.skipped());
        assertEquals(1, savedOrders.size());
        assertEquals(1, savedOrders.get(0).getItems().size(), "el omitido no se guarda en la orden");
    }

    @Test
    void sinOmitidosLaListaVieneVacia() {
        assertTrue(useCase.createToTarget(List.of(new RestockTargetCommand(4, 20))).skipped().isEmpty());
        assertTrue(useCase.create(List.of(new RestockItemCommand(4, 5))).skipped().isEmpty());
    }

    @Test
    void siNingunoNecesitaReposicionNoSeCreaLaOrdenYElErrorNombraATodos() {
        RestockNotNeededException e = assertThrows(RestockNotNeededException.class,
                () -> useCase.createToTarget(List.of(new RestockTargetCommand(4, 3), new RestockTargetCommand(5, 10))));
        assertTrue(e.getMessage().contains("Teclado Logitech") && e.getMessage().contains("Mouse MX Master"), e.getMessage());
        assertTrue(savedOrders.isEmpty());
    }

    @Test
    void unObjetivoNoPositivoSeRechaza() {
        assertThrows(InvalidQuantityException.class, () -> useCase.createToTarget(List.of(new RestockTargetCommand(4, 0))));
        assertThrows(InvalidQuantityException.class, () -> useCase.createToTarget(List.of(new RestockTargetCommand(4, -5))));
    }

    @Test
    void elObjetivoRespetaElMaximoPorProductoYLosProductosInexistentes() {
        // 3 -> 200 son 197 unidades y el máximo del test es 100
        assertThrows(InvalidQuantityException.class, () -> useCase.createToTarget(List.of(new RestockTargetCommand(4, 200))));
        assertThrows(ProductNotFoundException.class, () -> useCase.createToTarget(List.of(new RestockTargetCommand(99, 20))));
        assertTrue(savedOrders.isEmpty());
    }

    @Test
    void rechazaUnaCantidadQueSuperaElMaximoPorProducto() {
        InvalidQuantityException e = assertThrows(InvalidQuantityException.class,
                () -> useCase.create(List.of(new RestockItemCommand(4, 101))));
        assertTrue(e.getMessage().contains("Teclado Logitech") && e.getMessage().contains("100"), e.getMessage());
        assertTrue(savedOrders.isEmpty());
    }

    @Test
    void aceptaExactamenteElMaximo() {
        assertEquals(100, useCase.create(List.of(new RestockItemCommand(4, 100))).items().get(0).requestedQuantity());
    }

    @Test
    void rechazaMasProductosQueElMaximoPorOrden() {
        List<RestockItemCommand> demasiados = List.of(new RestockItemCommand(1, 1), new RestockItemCommand(2, 1),
                new RestockItemCommand(3, 1), new RestockItemCommand(4, 1));
        RestockOrderException e = assertThrows(RestockOrderException.class, () -> useCase.create(demasiados));
        assertTrue(e.getMessage().contains("3"), e.getMessage());
        assertTrue(savedOrders.isEmpty());
    }

    @Test
    void createsOrderWithCreatedStatus() {
        RestockOrderResult result = useCase.create(List.of(new RestockItemCommand(4, 17)));

        assertEquals(12L, result.id());
        assertEquals("CREATED", result.status());
        assertEquals("Teclado Logitech", result.items().get(0).productName());
        assertEquals(17, result.items().get(0).requestedQuantity());
    }

    @Test
    void unknownProductSavesNothing() {
        assertThrows(ProductNotFoundException.class, () -> useCase.create(List.of(new RestockItemCommand(99, 5))));
        assertTrue(savedOrders.isEmpty());
    }

    @Test
    void rejectsInvalidQuantityAndEmptyOrders() {
        assertThrows(InvalidQuantityException.class, () -> useCase.create(List.of(new RestockItemCommand(4, 0))));
        assertThrows(RestockOrderException.class, () -> useCase.create(List.of()));
        assertThrows(RestockOrderException.class, () -> useCase.create(
                List.of(new RestockItemCommand(4, 1), new RestockItemCommand(4, 2))));
    }
}
