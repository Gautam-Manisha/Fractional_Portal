package com.realestate.portal.payout.entity;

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
@Table(name = "payouts")
public class Payout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sale_id", nullable = false, updatable = false)
    private Long saleId;

    @Column(name = "investor_id", nullable = false, updatable = false)
    private Long investorId;

    @Column(nullable = false, updatable = false)
    private long units;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PayoutStatus status;

    @Column(name = "reference_id", nullable = false, unique = true, length = 128, updatable = false)
    private String referenceId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Payout() {
    }

    /** Created COMPLETED because the wallet credit commits in the same transaction. */
    public Payout(Long saleId, Long investorId, long units, BigDecimal amount, String referenceId) {
        this.saleId = saleId;
        this.investorId = investorId;
        this.units = units;
        this.amount = amount;
        this.referenceId = referenceId;
        this.status = PayoutStatus.COMPLETED;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getSaleId() {
        return saleId;
    }

    public Long getInvestorId() {
        return investorId;
    }

    public long getUnits() {
        return units;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PayoutStatus getStatus() {
        return status;
    }

    public String getReferenceId() {
        return referenceId;
    }
}
