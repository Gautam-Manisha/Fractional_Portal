package com.realestate.portal.investment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Request payload for purchasing fractional property units.
 * Monetary amount is intentionally omitted and always calculated server-side.
 */
public class CreateInvestmentRequest {

    @NotNull(message = "Requested units are required")
    @Positive(message = "Requested units must be greater than zero")
    private Long units;

    @Size(max = 128, message = "Idempotency key must not exceed 128 characters")
    private String idempotencyKey;

    public CreateInvestmentRequest() {
    }

    public CreateInvestmentRequest(Long units, String idempotencyKey) {
        this.units = units;
        this.idempotencyKey = idempotencyKey;
    }

    public Long getUnits() {
        return units;
    }

    public void setUnits(Long units) {
        this.units = units;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }
}
