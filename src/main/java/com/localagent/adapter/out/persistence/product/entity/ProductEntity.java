package com.localagent.adapter.out.persistence.product.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;

@Entity
@Table(name = "products")
public class ProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // En SQLite solo "integer primary key" es alias del rowid (autoincremento); con "bigint" el id quedaría nulo.
    // Se declara INTEGER para que schema-validation coincida con la columna.
    @JdbcTypeCode(SqlTypes.INTEGER)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int stock;

    @Column(name = "minimum_stock", nullable = false)
    private int minimumStock;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    protected ProductEntity() {
    }

    public ProductEntity(Long id, String name, int stock, int minimumStock, BigDecimal price) {
        this.id = id;
        this.name = name;
        this.stock = stock;
        this.minimumStock = minimumStock;
        this.price = price;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public int getStock() { return stock; }
    public int getMinimumStock() { return minimumStock; }
    public BigDecimal getPrice() { return price; }
}
