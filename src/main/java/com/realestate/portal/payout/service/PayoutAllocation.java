package com.realestate.portal.payout.service;

import java.math.BigDecimal;

public record PayoutAllocation(Long investorId, long units, BigDecimal amount) {
}
