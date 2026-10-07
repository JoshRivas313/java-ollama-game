package com.localagent.support;

import com.localagent.adapter.out.persistence.product.ProductPersistenceAdapter;
import com.localagent.adapter.out.persistence.restock.RestockOrderPersistenceAdapter;
import com.localagent.adapter.out.persistence.sale.SalePersistenceAdapter;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Prueba de persistencia contra SQLite real (en memoria), con la misma configuración y dialecto que la aplicación y
 * los adaptadores de verdad. Cada prueba corre en una transacción que se revierte, así que no deja datos.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@DataJpaTest(properties = {"spring.datasource.url=jdbc:sqlite::memory:",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.localagent.support.SqlRecorder"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ProductPersistenceAdapter.class, SalePersistenceAdapter.class, RestockOrderPersistenceAdapter.class})
public @interface SqliteJpaTest {
}
