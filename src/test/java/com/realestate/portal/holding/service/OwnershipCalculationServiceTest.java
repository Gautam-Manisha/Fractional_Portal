package com.realestate.portal.holding.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OwnershipCalculationServiceTest {

    private final OwnershipCalculationService service = new OwnershipCalculationService();

    @Test
    void calculatesExactQuarterOwnership() {
        BigDecimal fraction = service.calculateOwnershipFraction(25L, 100L);
        BigDecimal percentage = service.calculateOwnershipPercentage(25L, 100L);

        assertThat(fraction).isEqualByComparingTo("0.250000");
        assertThat(percentage).isEqualByComparingTo("25.0000");
    }

    @Test
    void calculatesRepeatingFractionWithDeterministicHalfUpRounding() {
        BigDecimal fraction = service.calculateOwnershipFraction(1L, 3L);
        BigDecimal percentage = service.calculateOwnershipPercentage(1L, 3L);

        assertThat(fraction).isEqualByComparingTo("0.333333");
        assertThat(percentage).isEqualByComparingTo("33.3333");
    }

    @Test
    void calculatesFullAndZeroOwnership() {
        assertThat(service.calculateOwnershipPercentage(100L, 100L)).isEqualByComparingTo("100.0000");
        assertThat(service.calculateOwnershipPercentage(0L, 100L)).isEqualByComparingTo("0.0000");
    }

    @Test
    void rejectsInvalidUnitInputs() {
        assertThatThrownBy(() -> service.calculateOwnershipFraction(10L, 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calculateOwnershipFraction(-1L, 100L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calculateOwnershipFraction(101L, 100L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
