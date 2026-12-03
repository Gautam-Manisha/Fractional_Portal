package com.realestate.portal.payout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.realestate.portal.common.exception.PayoutCalculationException;
import com.realestate.portal.payout.service.OwnershipShare;
import com.realestate.portal.payout.service.PayoutAllocation;
import com.realestate.portal.payout.service.PayoutCalculator;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PayoutCalculatorTest {

    private static BigDecimal amountFor(List<PayoutAllocation> allocations, long investorId) {
        return allocations.stream()
                .filter(a -> a.investorId() == investorId)
                .findFirst()
                .orElseThrow()
                .amount();
    }

    private static BigDecimal sum(List<PayoutAllocation> allocations) {
        return allocations.stream().map(PayoutAllocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String codeOf(Runnable action) {
        try {
            action.run();
            return "NONE";
        } catch (PayoutCalculationException ex) {
            return ex.getErrorCode();
        }
    }

    @Test
    void splitsSaleProportionallyToOwnedUnits() {
        List<PayoutAllocation> result = PayoutCalculator.allocate(new BigDecimal("120000"), 100, List.of(
                new OwnershipShare(1L, 25), new OwnershipShare(2L, 50), new OwnershipShare(3L, 25)));

        assertThat(amountFor(result, 1L)).isEqualByComparingTo("30000.00");
        assertThat(amountFor(result, 2L)).isEqualByComparingTo("60000.00");
        assertThat(amountFor(result, 3L)).isEqualByComparingTo("30000.00");
    }

    @Test
    void reconcilesRoundingDeterministicallyGivingLeftoverCentToLowestInvestorId() {
        List<PayoutAllocation> result = PayoutCalculator.allocate(new BigDecimal("100.00"), 3, List.of(
                new OwnershipShare(3L, 1), new OwnershipShare(1L, 1), new OwnershipShare(2L, 1)));

        assertThat(amountFor(result, 1L)).isEqualByComparingTo("33.34");
        assertThat(amountFor(result, 2L)).isEqualByComparingTo("33.33");
        assertThat(amountFor(result, 3L)).isEqualByComparingTo("33.33");
        assertThat(sum(result)).isEqualByComparingTo("100.00");
    }

    @Test
    void allocationsAlwaysSumExactlyToSalePrice() {
        List<OwnershipShare> shares = List.of(new OwnershipShare(1L, 1), new OwnershipShare(2L, 2),
                new OwnershipShare(3L, 4));
        for (String price : new String[]{"0.07", "1.00", "7.77", "99.99", "123456.78"}) {
            List<PayoutAllocation> result = PayoutCalculator.allocate(new BigDecimal(price), 7, shares);
            assertThat(sum(result)).as("sum for price " + price).isEqualByComparingTo(price);
        }
    }

    @Test
    void rejectsPartiallySubscribedProperty() {
        assertThat(codeOf(() -> PayoutCalculator.allocate(new BigDecimal("1000"), 100,
                List.of(new OwnershipShare(1L, 40), new OwnershipShare(2L, 30)))))
                .isEqualTo("PROPERTY_NOT_FULLY_SUBSCRIBED");
    }

    @Test
    void rejectsZeroUnitShare() {
        assertThat(codeOf(() -> PayoutCalculator.allocate(new BigDecimal("1000"), 100,
                List.of(new OwnershipShare(1L, 100), new OwnershipShare(2L, 0)))))
                .isEqualTo("NO_VALID_HOLDINGS");
    }

    @Test
    void rejectsDuplicateInvestorRows() {
        assertThat(codeOf(() -> PayoutCalculator.allocate(new BigDecimal("1000"), 100,
                List.of(new OwnershipShare(1L, 50), new OwnershipShare(1L, 50)))))
                .isEqualTo("DUPLICATE_HOLDING");
    }

    @Test
    void rejectsEmptyShares() {
        assertThat(codeOf(() -> PayoutCalculator.allocate(new BigDecimal("1000"), 100, List.of())))
                .isEqualTo("NO_VALID_HOLDINGS");
    }

    @Test
    void rejectsSalePriceTooSmallToPayEveryInvestor() {
        assertThat(codeOf(() -> PayoutCalculator.allocate(new BigDecimal("0.01"), 3, List.of(
                new OwnershipShare(1L, 1), new OwnershipShare(2L, 1), new OwnershipShare(3L, 1)))))
                .isEqualTo("SALE_PRICE_TOO_SMALL");
    }

    @Test
    void rejectsNonPositiveOrOverPreciseSalePrice() {
        assertThatThrownBy(() -> PayoutCalculator.allocate(new BigDecimal("-1"), 100,
                List.of(new OwnershipShare(1L, 100))))
                .isInstanceOf(com.realestate.portal.common.exception.InvalidFinancialOperationException.class);
        assertThatThrownBy(() -> PayoutCalculator.allocate(new BigDecimal("10.005"), 100,
                List.of(new OwnershipShare(1L, 100))))
                .isInstanceOf(com.realestate.portal.common.exception.InvalidFinancialOperationException.class);
    }
}
