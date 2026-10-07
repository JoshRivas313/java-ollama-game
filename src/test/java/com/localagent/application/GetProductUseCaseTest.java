package com.localagent.application;

import com.localagent.application.dto.ProductResult;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.usecase.GetProductUseCaseImpl;
import com.localagent.domain.exception.ProductNotFoundException;
import com.localagent.domain.model.Product;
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
        public List<Product> findAll() { return CATALOG; }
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
    void sinCoincidenciasOConUnNombreVacioEsUnProductoNoEncontrado() {
        assertThrows(ProductNotFoundException.class, () -> useCase.searchByName("tecaldo"));
        assertThrows(ProductNotFoundException.class, () -> useCase.searchByName("   "));
        assertThrows(ProductNotFoundException.class, () -> useCase.searchByName(null));
    }
}
