package com.realestate.portal.wallet.service;

import com.realestate.portal.common.exception.InvalidFinancialOperationException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money validation shared by wallet, sale and payout code. All money is BigDecimal at scale 2. */
public final class MoneyRules {

    public static final int SCALE = 2;

    private MoneyRules() {
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal requirePositiveAmount(BigDecimal amount, String field) {
        if (amount == null) {
            throw new InvalidFinancialOperationException("INVALID_AMOUNT", field + " is required");
        }
        if (amount.signum() <= 0) {
            throw new InvalidFinancialOperationException("INVALID_AMOUNT", field + " must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > SCALE) {
            throw new InvalidFinancialOperationException("INVALID_AMOUNT",
                    field + " must have at most 2 decimal places");
        }
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }
}
