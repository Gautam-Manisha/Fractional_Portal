package com.realestate.portal.holding.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Single source of truth for deterministic fractional ownership calculations.
 *
 * <p>All calculations strictly use {@link BigDecimal} (no floating-point arithmetic):
 * <ul>
 *   <li>Ownership fraction = {@code unitsOwned / totalPropertyUnits}, scale 6, {@link RoundingMode#HALF_UP}.</li>
 *   <li>Ownership percentage = {@code ownershipFraction * 100}, scale 4, {@link RoundingMode#HALF_UP}.</li>
 * </ul>
 *
 * <p>Member 4's payout module can inject this service directly to compute proportional investor payouts.
 */
@Service
public class OwnershipCalculationService {

    public static final int FRACTION_SCALE = 6;
    public static final int PERCENTAGE_SCALE = 4;
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    /**
     * Computes fractional ownership in range [0, 1] with scale 6 and HALF_UP rounding.
     */
    public BigDecimal calculateOwnershipFraction(long unitsOwned, long totalPropertyUnits) {
        if (totalPropertyUnits <= 0) {
            throw new IllegalArgumentException("Total property units must be positive");
        }
        if (unitsOwned < 0) {
            throw new IllegalArgumentException("Units owned cannot be negative");
        }
        if (unitsOwned > totalPropertyUnits) {
            throw new IllegalArgumentException("Units owned cannot exceed total property units");
        }
        return BigDecimal.valueOf(unitsOwned)
                .divide(BigDecimal.valueOf(totalPropertyUnits), FRACTION_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Computes ownership percentage in range [0, 100] with scale 4 and HALF_UP rounding.
     * Example: 25 units out of 100 total units -> {@code 25.0000}.
     */
    public BigDecimal calculateOwnershipPercentage(long unitsOwned, long totalPropertyUnits) {
        return calculateOwnershipFraction(unitsOwned, totalPropertyUnits)
                .multiply(ONE_HUNDRED)
                .setScale(PERCENTAGE_SCALE, RoundingMode.HALF_UP);
    }
}
