package com.realestate.portal.payout.dto;

import com.realestate.portal.payout.entity.Payout;
import java.math.BigDecimal;

public record PayoutResponse(Long investorId, long units, BigDecimal amount, String status, String referenceId) {

    public static PayoutResponse from(Payout payout) {
        return new PayoutResponse(payout.getInvestorId(), payout.getUnits(), payout.getAmount(),
                payout.getStatus().name(), payout.getReferenceId());
    }
}
