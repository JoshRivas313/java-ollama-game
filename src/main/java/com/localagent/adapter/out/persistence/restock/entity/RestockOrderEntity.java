package com.localagent.adapter.out.persistence.restock.entity;

import com.localagent.domain.valueobject.RestockStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "restock_orders")
public class RestockOrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RestockStatus status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "order_id")
    private List<RestockOrderItemEntity> items = new ArrayList<>();

    protected RestockOrderEntity() {
    }

    public RestockOrderEntity(Long id, RestockStatus status, LocalDateTime createdAt,
                              List<RestockOrderItemEntity> items) {
        this.id = id;
        this.status = status;
        this.createdAt = createdAt;
        this.items = new ArrayList<>(items);
    }

    public Long getId() { return id; }
    public RestockStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<RestockOrderItemEntity> getItems() { return items; }
}
