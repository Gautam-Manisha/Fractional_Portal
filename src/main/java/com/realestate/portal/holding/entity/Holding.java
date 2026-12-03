package com.realestate.portal.holding.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Represents an investor's aggregate ownership stake in a specific property.
 * Enforces uniqueness per (investorId, propertyId).
 */
@Entity
@Table(
        name = "holdings",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_holding_investor_property",
                columnNames = {"investor_id", "property_id"}
        )
)
public class Holding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "investor_id", nullable = false)
    private Long investorId;

    @Column(name = "property_id", nullable = false)
    private Long propertyId;

    @Column(name = "units_owned", nullable = false)
    private Long unitsOwned;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Holding() {
    }

    public Holding(Long investorId, Long propertyId, Long unitsOwned) {
        this.investorId = investorId;
        this.propertyId = propertyId;
        this.unitsOwned = unitsOwned;
    }

    public void addUnits(long additionalUnits) {
        if (additionalUnits <= 0) {
            throw new IllegalArgumentException("Additional units must be greater than zero");
        }
        this.unitsOwned = this.unitsOwned + additionalUnits;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getInvestorId() {
        return investorId;
    }

    public Long getPropertyId() {
        return propertyId;
    }

    public Long getUnitsOwned() {
        return unitsOwned;
    }

    public void setUnitsOwned(Long unitsOwned) {
        this.unitsOwned = unitsOwned;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
