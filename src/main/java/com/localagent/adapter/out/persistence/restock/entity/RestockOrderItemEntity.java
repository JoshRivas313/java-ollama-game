package com.localagent.adapter.out.persistence.restock.entity;

import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

    // La orden es la dueña de la relación: la clave foránea se escribe en el mismo INSERT del ítem. Con un
    // @OneToMany unidireccional Hibernate hacía INSERT con order_id nulo y luego un UPDATE por cada ítem.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private RestockOrderEntity order;

    protected RestockOrderItemEntity() {
    }

    public RestockOrderItemEntity(long productId, int quantity) {
        this.productId = productId;
        this.quantity = quantity;
    }

    void attachTo(RestockOrderEntity order) { this.order = order; }

    public long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
}
