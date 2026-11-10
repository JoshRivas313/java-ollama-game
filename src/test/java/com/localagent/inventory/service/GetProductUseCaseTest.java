package com.localagent.inventory.service;

import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.inventory.service.ProductResult;
import com.localagent.inventory.service.ProductPersistencePort;
import com.localagent.inventory.service.GetProductUseCaseImpl;
import com.localagent.inventory.model.ProductNotFoundException;
import com.localagent.inventory.model.Product;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GetProductUseCaseTest {

    private static final List<Product> CATALOG = List.of(
            new Product(3L, "Mouse MX Master", 2, 8, new BigDecimal("450")),
            new Product(5L, "Mouse Logitech", 20, 10, new BigDecimal("60")),
            new Product(2L, "Teclado Logitech", 3, 10, new BigDecimal("180")));

    /** Persistencia falsa con la misma regla que el adaptador real: coincidencia parcial sin distinguir mayúsculas. */
    private final GetProductUseCaseImpl useCase = new GetProductUseCaseImpl(new ProductPersistencePort() {
        public Optional<Product> findById(long id) { return CATALOG.stream().filter(p -> p.getId() == id).findFirst(); }
        public List<Product> searchByName(String name) {
            return name == null || name.isBlank() ? List.of() : CATALOG.stream()
                    .filter(p -> p.getName().toLowerCase().contains(name.trim().toLowerCase())).toList();
        }
        public PageResult<Product> findPage(PageQuery q) {
            int from = Math.min(q.page() * q.size(), CATALOG.size());
            int to = Math.min(from + q.size(), CATALOG.size());
            return new PageResult<>(CATALOG.subList(from, to), q.page(), q.size(), CATALOG.size());
        }
        public List<Product> findAllById(Collection<Long> ids) { return CATALOG; }
        public List<Product> findLowStock() { return List.of(); }
        public Product save(Product product) { return product; }
    });

    @Test
    void unNombreAmbiguoDevuelveTodasLasCoincidenciasEnLugarDeElegirUna() {
        List<ProductResult> r = useCase.searchByName("mouse");
        assertEquals(2, r.size());
        assertTrue(r.stream().anyMatch(p -> p.name().equals("Mouse MX Master")));
        assertTrue(r.stream().anyMatch(p -> p.name().equals("Mouse Logitech")));
    }

    @Test
    void unNombreUnicoDevuelveUnSoloProductoConSuStock() {
        List<ProductResult> r = useCase.searchByName("teclado");
        assertEquals(1, r.size());
        assertEquals(3, r.get(0).stock());
        assertTrue(r.get(0).lowStock());
    }

    @Test
    void listaPorPaginasConElTotalYMapeaAResultado() {
        PageResult<com.localagent.inventory.service.ProductResult> first = useCase.getPage(new PageQuery(0, 2));
        assertEquals(2, first.content().size());
        assertEquals(3, first.totalElements());
        assertEquals(2, first.totalPages());
        assertEquals(false, first.last());
        assertEquals("Mouse MX Master", first.content().get(0).name());

        PageResult<com.localagent.inventory.service.ProductResult> second = useCase.getPage(new PageQuery(1, 2));
        assertEquals(1, second.content().size());
        assertEquals(true, second.last());
        assertEquals(0, useCase.getPage(new PageQuery(5, 2)).content().size());   // más allá del final: vacía, no falla
    }

    @Test
    void sinCoincidenciasOConUnNombreVacioEsUnProductoNoEncontrado() {
        assertThrows(ProductNotFoundException.class, () -> useCase.searchByName("tecaldo"));
        assertThrows(ProductNotFoundException.class, () -> useCase.searchByName("   "));
        assertThrows(ProductNotFoundException.class, () -> useCase.searchByName(null));
    }
}
