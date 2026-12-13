package com.aneesh.grpc.product.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.aneesh.grpc.product.service.ProductCommand;

@Entity
@Table(name = "products")
public class ProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "price_cents", nullable = false)
    private long priceCents;

    @Column(nullable = false, length = 50)
    private String category;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ProductEntity() {
    }

    public static ProductEntity from(ProductCommand command, Instant now) {
        ProductEntity product = new ProductEntity();
        product.apply(command);
        product.createdAt = now;
        return product;
    }

    public void apply(ProductCommand command) {
        this.name = command.name();
        this.description = command.description();
        this.priceCents = command.priceCents();
        this.category = command.category();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public long getPriceCents() {
        return priceCents;
    }

    public String getCategory() {
        return category;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
