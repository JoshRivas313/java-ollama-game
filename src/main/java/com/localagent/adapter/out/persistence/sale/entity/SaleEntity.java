package com.localagent.adapter.out.persistence.sale.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "sales")
public class SaleEntity {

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

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "sale_date", nullable = false)
    private LocalDate date;

    protected SaleEntity() {
    }

    public SaleEntity(Long id, long productId, int quantity, BigDecimal total, LocalDate date) {
        this.id = id;
        this.productId = productId;
        this.quantity = quantity;
        this.total = total;
        this.date = date;
    }

    public Long getId() { return id; }
    public long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public BigDecimal getTotal() { return total; }
    public LocalDate getDate() { return date; }
}
