package com.realestate.portal.holding.dto;

import com.realestate.portal.property.entity.PropertyStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PortfolioHoldingResponse(
        Long holdingId,
        Long propertyId,
        String propertyName,
        PropertyStatus propertyStatus,
        Long unitsOwned,
        Long totalPropertyUnits,
        Long availablePropertyUnits,
        BigDecimal pricePerUnit,
        BigDecimal ownershipFraction,
        BigDecimal ownershipPercentage,
        BigDecimal investmentAmount,
        Instant createdAt,
        Instant updatedAt
) {
}
