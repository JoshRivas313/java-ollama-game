package com.localagent.adapter.out.persistence.restock.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "restock_order_items")
public class RestockOrderItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // En SQLite solo "integer primary key" es alias del rowid (autoincremento); con "bigint" el id quedaría nulo.
    // Se declara INTEGER para que schema-validation coincida con la columna.
    @JdbcTypeCode(SqlTypes.INTEGER)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private long productId;

    @Column(nullable = false)
    private int quantity;

    protected RestockOrderItemEntity() {
    }

    public RestockOrderItemEntity(long productId, int quantity) {
        this.productId = productId;
        this.quantity = quantity;
    }

    public long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
}
