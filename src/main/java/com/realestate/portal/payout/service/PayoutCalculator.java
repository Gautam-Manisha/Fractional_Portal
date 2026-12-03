package com.realestate.portal.payout.service;

import com.realestate.portal.common.exception.PayoutCalculationException;
import com.realestate.portal.wallet.service.MoneyRules;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Deterministic ownership split with rounding reconciliation. Pure Java with no Spring or I/O dependencies.
 *
 * <p>Largest-remainder rule:
 * <ol>
 *   <li>Each investor gets {@code floor(salePrice * units / totalUnits)} at cent precision.</li>
 *   <li>The leftover cents, salePrice minus the sum of those floors, go out one cent at a time.</li>
 *   <li>Cents go to the largest discarded fraction first. Ties go to the lower investor id.</li>
 * </ol>
 * The allocations always sum exactly to the sale price.
 */
public final class PayoutCalculator {

    /** Intermediate precision. Wide enough that truncation never crosses a cent boundary by mistake. */
    private static final int WORK_SCALE = 10;
    private static final BigDecimal ONE_CENT = BigDecimal.ONE.movePointLeft(MoneyRules.SCALE);

    private PayoutCalculator() {
    }

    public static List<PayoutAllocation> allocate(BigDecimal rawSalePrice, long totalUnits,
                                                  List<OwnershipShare> shares) {
        BigDecimal salePrice = MoneyRules.requirePositiveAmount(rawSalePrice, "salePrice");
        if (totalUnits <= 0) {
            throw new PayoutCalculationException("INVALID_PROPERTY_UNITS",
                    "Property must have a positive number of total units");
        }
        if (shares == null || shares.isEmpty()) {
            throw new PayoutCalculationException("NO_VALID_HOLDINGS", "Property has no investor holdings to pay out");
        }
        validateShares(shares, totalUnits);

        List<OwnershipShare> ordered = shares.stream()
                .sorted(Comparator.comparing(OwnershipShare::investorId))
                .toList();
        int n = ordered.size();
        BigDecimal total = BigDecimal.valueOf(totalUnits);

        BigDecimal[] floored = new BigDecimal[n];
        BigDecimal[] fraction = new BigDecimal[n];
        BigDecimal allocated = MoneyRules.zero();
        for (int i = 0; i < n; i++) {
            BigDecimal exact = salePrice
                    .multiply(BigDecimal.valueOf(ordered.get(i).units()))
                    .divide(total, WORK_SCALE, RoundingMode.DOWN);
            floored[i] = exact.setScale(MoneyRules.SCALE, RoundingMode.DOWN);
            fraction[i] = exact.subtract(floored[i]);
            allocated = allocated.add(floored[i]);
        }

        int leftoverCents = salePrice.subtract(allocated).movePointRight(MoneyRules.SCALE).intValueExact();
        if (leftoverCents < 0 || leftoverCents > n) {
            throw new IllegalStateException("Rounding reconciliation failed: leftover cents " + leftoverCents);
        }

        // Fraction descending, then array index ascending (investor id ascending).
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> {
            int byFraction = fraction[b].compareTo(fraction[a]);
            return byFraction != 0 ? byFraction : Integer.compare(a, b);
        });

        BigDecimal[] amounts = floored.clone();
        for (int k = 0; k < leftoverCents; k++) {
            amounts[order[k]] = amounts[order[k]].add(ONE_CENT);
        }

        List<PayoutAllocation> result = new ArrayList<>(n);
        BigDecimal sum = MoneyRules.zero();
        for (int i = 0; i < n; i++) {
            if (amounts[i].signum() <= 0) {
                throw new PayoutCalculationException("SALE_PRICE_TOO_SMALL",
                        "Sale price is too small to pay every investor a positive amount");
            }
            OwnershipShare share = ordered.get(i);
            result.add(new PayoutAllocation(share.investorId(), share.units(), amounts[i]));
            sum = sum.add(amounts[i]);
        }
        if (sum.compareTo(salePrice) != 0) {
            throw new IllegalStateException("Payout reconciliation mismatch: " + sum + " vs " + salePrice);
        }
        return List.copyOf(result);
    }

    private static void validateShares(List<OwnershipShare> shares, long totalUnits) {
        Set<Long> seen = new HashSet<>();
        long held = 0;
        for (OwnershipShare share : shares) {
            if (share == null || share.investorId() == null || share.units() <= 0) {
                throw new PayoutCalculationException("NO_VALID_HOLDINGS",
                        "Every holding needs an investor and a positive unit count");
            }
            if (!seen.add(share.investorId())) {
                throw new PayoutCalculationException("DUPLICATE_HOLDING",
                        "Investor " + share.investorId() + " has more than one holding row");
            }
            held = Math.addExact(held, share.units());
        }
        if (held != totalUnits) {
            throw new PayoutCalculationException("PROPERTY_NOT_FULLY_SUBSCRIBED",
                    "Holdings total " + held + " units but the property has " + totalUnits);
        }
    }
}
