package com.localagent.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertFalse;
import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
import com.localagent.adapter.out.persistence.product.ProductPersistenceAdapter;
import com.localagent.domain.model.Product;
import com.localagent.support.SqliteJpaTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SqliteJpaTest
class ProductPersistenceAdapterTest {

    @Autowired ProductPersistenceAdapter adapter;

    private Product save(String name, int stock, int min) {
        return adapter.save(new Product(null, name, stock, min, new BigDecimal("10.50")));
    }

    private static List<String> names(List<Product> products) {
        return products.stream().map(Product::getName).toList();
    }

    @Test
    void guardaAsignaIdYRecuperaTodosLosCampos() {
        Product saved = save("Teclado Logitech", 3, 10);

        assertNotNull(saved.getId());
        Product found = adapter.findById(saved.getId()).orElseThrow();
        assertEquals("Teclado Logitech", found.getName());
        assertEquals(3, found.getStock());
        assertEquals(10, found.getMinimumStock());
        assertEquals(0, new BigDecimal("10.50").compareTo(found.getPrice()));
    }

    @Test
    void guardarUnProductoConIdActualizaEnLugarDeDuplicar() {
        Product saved = save("Webcam HD", 4, 6);
        saved.increaseStock(5);
        adapter.save(saved);

        assertEquals(9, adapter.findById(saved.getId()).orElseThrow().getStock());
        assertEquals(1, adapter.findPage(new PageQuery(0, 10)).totalElements());
    }

    @Test
    void listaPorPaginasOrdenadasPorIdConElTotal() {
        for (int i = 1; i <= 5; i++) {
            save("Producto " + i, 5, 5);
        }

        PageResult<Product> first = adapter.findPage(new PageQuery(0, 2));
        assertEquals(List.of("Producto 1", "Producto 2"), names(first.content()));
        assertEquals(5, first.totalElements());
        assertEquals(3, first.totalPages());
        assertFalse(first.last());

        PageResult<Product> last = adapter.findPage(new PageQuery(2, 2));
        assertEquals(List.of("Producto 5"), names(last.content()));
        assertTrue(last.last());

        assertTrue(adapter.findPage(new PageQuery(9, 2)).content().isEmpty());
    }

    @Test
    void unIdInexistenteNoEncuentraNada() {
        assertTrue(adapter.findById(9999).isEmpty());
    }

    @Test
    void laBusquedaPorNombreEsParcialSinDistinguirMayusculasYOrdenadaPorId() {
        save("Mouse MX Master", 2, 8);
        save("Mouse Logitech", 20, 10);
        save("Teclado Logitech", 3, 10);

        assertEquals(List.of("Mouse MX Master", "Mouse Logitech"), names(adapter.searchByName("mouse")));
        assertEquals(List.of("Mouse Logitech", "Teclado Logitech"), names(adapter.searchByName("LOGITECH")));
        assertEquals(List.of("Teclado Logitech"), names(adapter.searchByName("  teclado  ")));
    }

    @Test
    void sinCoincidenciaONombreVacioNoDevuelveNada() {
        save("Mouse MX Master", 2, 8);
        assertTrue(adapter.searchByName("tecaldo").isEmpty());
        assertTrue(adapter.searchByName("   ").isEmpty());
        assertTrue(adapter.searchByName(null).isEmpty());
    }

    @Test
    void losComodinesDeLikeSeEscapanYNoCoincidenConTodo() {
        save("Mouse MX Master", 2, 8);
        save("Cable_USB", 5, 5);

        assertTrue(adapter.searchByName("%").isEmpty(), "% no debe coincidir con todos los productos");
        assertEquals(List.of("Cable_USB"), names(adapter.searchByName("_USB")));
        assertTrue(adapter.searchByName("Cable_").size() == 1);
        assertTrue(adapter.searchByName("Mou_e").isEmpty(), "_ no debe comportarse como comodín de un carácter");
    }

    @Test
    void laBusquedaDevuelveComoMaximoDiezCoincidencias() {
        for (int i = 1; i <= 12; i++) {
            save("Cable " + i, 5, 5);
        }
        List<Product> found = adapter.searchByName("cable");
        assertEquals(10, found.size());
        assertEquals("Cable 1", found.get(0).getName());
    }

    @Test
    void elStockBajoEsEstrictamenteMenorQueElMinimo() {
        save("Bajo", 3, 10);
        save("Justo en el minimo", 10, 10);
        save("Sobrado", 20, 10);
        save("Sin stock", 0, 5);

        assertEquals(List.of("Bajo", "Sin stock"), names(adapter.findLowStock()));
    }

    @Test
    void buscaVariosPorId() {
        Product a = save("A", 1, 1);
        save("B", 1, 1);
        Product c = save("C", 1, 1);

        assertEquals(List.of("A", "C"), names(adapter.findAllById(List.of(a.getId(), c.getId()))));
    }
}
