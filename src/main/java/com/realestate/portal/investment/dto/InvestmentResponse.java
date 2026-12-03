package com.realestate.portal.investment.dto;

import com.realestate.portal.investment.entity.InvestmentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record InvestmentResponse(
        Long investmentId,
        Long investorId,
        Long propertyId,
        String propertyName,
        Long units,
        BigDecimal pricePerUnit,
        BigDecimal amount,
        InvestmentStatus status,
        String idempotencyKey,
        boolean idempotentReplay,
        Long holdingUnitsOwned,
        BigDecimal ownershipPercentage,
        Instant createdAt
) {
}
