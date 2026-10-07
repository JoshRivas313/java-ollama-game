package com.localagent.adapter.out.persistence.restock.entity;

import com.localagent.domain.valueobject.RestockStatus;
import org.hibernate.annotations.BatchSize;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "restock_orders")
public class RestockOrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // En SQLite solo "integer primary key" es alias del rowid (autoincremento); con "bigint" el id quedaría nulo.
    // Se declara INTEGER para que schema-validation coincida con la columna.
    @JdbcTypeCode(SqlTypes.INTEGER)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RestockStatus status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    // LAZY (por defecto) + @BatchSize: al listar N órdenes los ítems se cargan en lotes de 50, no de uno en uno.
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 50)
    private List<RestockOrderItemEntity> items = new ArrayList<>();

    protected RestockOrderEntity() {
    }

    public RestockOrderEntity(Long id, RestockStatus status, LocalDateTime createdAt,
                              List<RestockOrderItemEntity> items) {
        this.id = id;
        this.status = status;
        this.createdAt = createdAt;
        items.forEach(this::addItem);
    }

    /** Mantiene los dos lados de la relación en sincronía. */
    private void addItem(RestockOrderItemEntity item) {
        items.add(item);
        item.attachTo(this);
    }

    public Long getId() { return id; }
    public RestockStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<RestockOrderItemEntity> getItems() { return items; }
}
