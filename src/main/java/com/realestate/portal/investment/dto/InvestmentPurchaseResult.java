package com.realestate.portal.investment.dto;

public record InvestmentPurchaseResult(
        InvestmentResponse response,
        boolean created
) {
}
