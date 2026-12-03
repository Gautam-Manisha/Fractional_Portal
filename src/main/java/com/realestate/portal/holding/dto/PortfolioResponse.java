package com.realestate.portal.holding.dto;

import java.math.BigDecimal;
import java.util.List;

public record PortfolioResponse(
        Long investorId,
        int totalProperties,
        Long totalUnitsOwned,
        BigDecimal totalInvestedAmount,
        List<PortfolioHoldingResponse> holdings
) {
}
