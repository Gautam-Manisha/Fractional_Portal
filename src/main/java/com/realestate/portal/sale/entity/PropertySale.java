package com.realestate.portal.sale.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "property_sales")
public class PropertySale {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "property_id", nullable = false, unique = true, updatable = false)
    private Long propertyId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128, updatable = false)
    private String idempotencyKey;

    @Column(name = "sale_price", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal salePrice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SaleStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PropertySale() {
    }

    public PropertySale(Long propertyId, String idempotencyKey, BigDecimal salePrice) {
        this.propertyId = propertyId;
        this.idempotencyKey = idempotencyKey;
        this.salePrice = salePrice;
        this.status = SaleStatus.COMPLETED;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getPropertyId() {
        return propertyId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public BigDecimal getSalePrice() {
        return salePrice;
    }

    public SaleStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
