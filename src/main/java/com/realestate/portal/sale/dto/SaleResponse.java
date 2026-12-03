package com.realestate.portal.sale.dto;

import com.realestate.portal.payout.dto.PayoutResponse;
import com.realestate.portal.payout.entity.Payout;
import com.realestate.portal.sale.entity.PropertySale;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleResponse(
        Long saleId,
        Long propertyId,
        BigDecimal salePrice,
        String status,
        Instant createdAt,
        List<PayoutResponse> payouts) {

    public static SaleResponse of(PropertySale sale, List<Payout> payouts) {
        return new SaleResponse(
                sale.getId(),
                sale.getPropertyId(),
                sale.getSalePrice(),
                sale.getStatus().name(),
                sale.getCreatedAt(),
                payouts.stream().map(PayoutResponse::from).toList());
    }
}
