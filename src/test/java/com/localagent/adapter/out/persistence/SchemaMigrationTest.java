package com.localagent.adapter.out.persistence;

import com.localagent.support.SqliteJpaTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El esquema lo crea Flyway; Hibernate solo lo valida (el contexto arranca con ddl-auto=validate). */
@SqliteJpaTest
class SchemaMigrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void flywayAplicoLaMigracionInicial() {
        Integer ok = jdbc.queryForObject("select count(*) from flyway_schema_history where success = 1 and version = '1'", Integer.class);
        assertEquals(1, ok);
    }

    @Test
    void existenLosIndicesDeLasConsultasFrecuentes() {
        List<String> indices = jdbc.queryForList("select name from sqlite_master where type = 'index' and name like 'idx_%'", String.class);
        assertTrue(indices.containsAll(List.of("idx_sales_sale_date", "idx_restock_order_items_order_id", "idx_sales_product_id")), indices.toString());
    }

    @Test
    void lasClavesForaneasSeAplican() {
        // Una venta de un producto que no existe ya no puede guardarse (antes la base lo aceptaba).
        assertConstraintViolation("insert into sales (sale_date, product_id, quantity, total) values ('2026-10-05', 999, 1, 10)", "FOREIGN KEY");
        assertConstraintViolation("insert into restock_order_items (product_id, quantity, order_id) values (999, 1, null)", "FOREIGN KEY");
    }

    @Test
    void elEstadoDeUnaOrdenSoloAceptaLosValoresDelEnum() {
        assertConstraintViolation("insert into restock_orders (created_at, status) values ('2026-10-06T10:00:00', 'INVENTADO')", "CHECK");
    }

    /** Spring traduce los errores de SQLite como UncategorizedSQLException; lo que importa es que la base rechaza la fila. */
    private void assertConstraintViolation(String sql, String kind) {
        DataAccessException e = assertThrows(DataAccessException.class, () -> jdbc.update(sql));
        assertTrue(String.valueOf(e.getMessage()).toUpperCase().contains(kind), e.getMessage());
    }

    /**
     * Una base creada antes con ddl-auto=update (sin historial de Flyway ni índices) debe migrarse sin perder datos:
     * las tablas se conservan y solo se añaden los índices que faltaban.
     */
    @Test
    void unaBaseCreadaConHibernateSeMigraSinPerderDatos(@TempDir Path dir) throws Exception {
        String url = "jdbc:sqlite:" + dir.resolve("antigua.db");
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("create table products (id integer, minimum_stock integer not null, name varchar(255) not null, price numeric(12,2) not null, stock integer not null, primary key (id))");
            s.execute("create table restock_orders (id integer, created_at timestamp not null, status varchar(255) not null check (status in ('CREATED','PROCESSING','COMPLETED','CANCELLED')), primary key (id))");
            s.execute("create table restock_order_items (id integer, product_id bigint not null, quantity integer not null, order_id bigint, primary key (id))");
            s.execute("create table sales (id integer, sale_date date not null, product_id bigint not null, quantity integer not null, total numeric(12,2) not null, primary key (id))");
            s.execute("insert into products (name, stock, minimum_stock, price) values ('Teclado', 3, 10, 180)");
        }

        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration")
                .baselineOnMigrate(true).baselineVersion("0").load().migrate();

        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            var products = s.executeQuery("select count(*) from products");
            products.next();
            assertEquals(1, products.getInt(1), "los datos existentes se conservan");
            var indexes = s.executeQuery("select count(*) from sqlite_master where type = 'index' and name = 'idx_sales_sale_date'");
            indexes.next();
            assertEquals(1, indexes.getInt(1), "se crean los índices que faltaban");
        }
    }
}
