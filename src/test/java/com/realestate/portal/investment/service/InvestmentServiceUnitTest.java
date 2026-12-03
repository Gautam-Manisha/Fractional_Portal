package com.realestate.portal.investment.service;

import com.realestate.portal.common.exception.DuplicateIdempotencyKeyException;
import com.realestate.portal.common.exception.InsufficientBalanceException;
import com.realestate.portal.common.exception.InsufficientUnitsException;
import com.realestate.portal.common.exception.InvalidInvestmentException;
import com.realestate.portal.common.exception.PropertyNotInvestableException;
import com.realestate.portal.common.exception.ResourceNotFoundException;
import com.realestate.portal.common.exception.UnauthorizedInvestorException;
import com.realestate.portal.holding.entity.Holding;
import com.realestate.portal.holding.repository.HoldingRepository;
import com.realestate.portal.holding.service.HoldingService;
import com.realestate.portal.holding.service.OwnershipCalculationService;
import com.realestate.portal.investment.dto.CreateInvestmentRequest;
import com.realestate.portal.investment.dto.InvestmentPurchaseResult;
import com.realestate.portal.investment.entity.Investment;
import com.realestate.portal.investment.entity.InvestmentStatus;
import com.realestate.portal.investment.repository.InvestmentRepository;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.property.repository.PropertyRepository;
import com.realestate.portal.security.CurrentInvestorProvider;
import com.realestate.portal.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvestmentServiceUnitTest {

    @Mock
    private InvestmentRepository investmentRepository;
    @Mock
    private PropertyRepository propertyRepository;
    @Mock
    private HoldingRepository holdingRepository;
    @Mock
    private HoldingService holdingService;
    @Mock
    private WalletService walletService;
    @Mock
    private CurrentInvestorProvider currentInvestorProvider;

    private InvestmentService investmentService;

    @BeforeEach
    void setUp() {
        OwnershipCalculationService ownershipCalculationService = new OwnershipCalculationService();
        investmentService = new InvestmentService(
                investmentRepository,
                propertyRepository,
                holdingRepository,
                holdingService,
                ownershipCalculationService,
                walletService,
                currentInvestorProvider
        );
    }

    @Test
    void successfulInvestmentCalculatesServerAmountAndDebitsWallet() {
        Property property = approvedProperty(10L, 100L, 50L, new BigDecimal("250.50"));
        when(currentInvestorProvider.requireAuthenticatedInvestorId()).thenReturn(1L);
        when(investmentRepository.findByInvestorIdAndIdempotencyKey(1L, "KEY-1")).thenReturn(Optional.empty());
        when(propertyRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(property));
        when(investmentRepository.saveAndFlush(any(Investment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(holdingService.recordPurchase(1L, 10L, 10L)).thenReturn(new Holding(1L, 10L, 10L));
        when(propertyRepository.saveAndFlush(any(Property.class))).thenAnswer(inv -> inv.getArgument(0));

        InvestmentPurchaseResult result = investmentService.purchaseUnits(
                10L,
                new CreateInvestmentRequest(10L, null),
                "KEY-1"
        );

        assertThat(result.created()).isTrue();
        assertThat(result.response().amount()).isEqualByComparingTo("2505.00");
        assertThat(result.response().ownershipPercentage()).isEqualByComparingTo("10.0000");
        assertThat(property.getAvailableUnits()).isEqualTo(40L);

        ArgumentCaptor<BigDecimal> amountCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        verify(walletService).debitForInvestment(eq(1L), amountCaptor.capture(), eq("INV-1-10-KEY-1"));
        assertThat(amountCaptor.getValue()).isEqualByComparingTo("2505.00");
    }

    @Test
    void rejectsZeroAndNegativeUnits() {
        when(currentInvestorProvider.requireAuthenticatedInvestorId()).thenReturn(1L);

        assertThatThrownBy(() -> investmentService.purchaseUnits(10L, new CreateInvestmentRequest(0L, "K1"), null))
                .isInstanceOf(InvalidInvestmentException.class);
        assertThatThrownBy(() -> investmentService.purchaseUnits(10L, new CreateInvestmentRequest(-3L, "K2"), null))
                .isInstanceOf(InvalidInvestmentException.class);

        verifyNoInteractions(propertyRepository, walletService, holdingService);
    }

    @Test
    void rejectsUnauthenticatedInvestor() {
        when(currentInvestorProvider.requireAuthenticatedInvestorId())
                .thenThrow(new UnauthorizedInvestorException("Authenticated investor is required"));

        assertThatThrownBy(() -> investmentService.purchaseUnits(10L, new CreateInvestmentRequest(5L, "K1"), null))
                .isInstanceOf(UnauthorizedInvestorException.class);

        verifyNoInteractions(propertyRepository, walletService, holdingService);
    }

    @Test
    void rejectsPropertyNotFound() {
        when(currentInvestorProvider.requireAuthenticatedInvestorId()).thenReturn(1L);
        when(investmentRepository.findByInvestorIdAndIdempotencyKey(1L, "KEY-404")).thenReturn(Optional.empty());
        when(propertyRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> investmentService.purchaseUnits(999L, new CreateInvestmentRequest(5L, null), "KEY-404"))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(walletService, holdingService);
    }

    @Test
    void rejectsNonApprovedAndSoldProperties() {
        when(currentInvestorProvider.requireAuthenticatedInvestorId()).thenReturn(1L);
        when(investmentRepository.findByInvestorIdAndIdempotencyKey(eq(1L), any())).thenReturn(Optional.empty());

        for (PropertyStatus badStatus : new PropertyStatus[]{
                PropertyStatus.DRAFT,
                PropertyStatus.PENDING_APPROVAL,
                PropertyStatus.REJECTED,
                PropertyStatus.SOLD
        }) {
            Property prop = approvedProperty(10L, 100L, 50L, new BigDecimal("100.00"));
            prop.setStatus(badStatus);
            when(propertyRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(prop));

            assertThatThrownBy(() -> investmentService.purchaseUnits(
                    10L, new CreateInvestmentRequest(5L, null), "KEY-" + badStatus.name()))
                    .isInstanceOf(PropertyNotInvestableException.class);
        }

        verifyNoInteractions(walletService, holdingService);
    }

    @Test
    void rejectsMoreUnitsThanAvailable() {
        Property property = approvedProperty(10L, 100L, 5L, new BigDecimal("100.00"));
        when(currentInvestorProvider.requireAuthenticatedInvestorId()).thenReturn(1L);
        when(investmentRepository.findByInvestorIdAndIdempotencyKey(1L, "KEY-CAP")).thenReturn(Optional.empty());
        when(propertyRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(property));

        assertThatThrownBy(() -> investmentService.purchaseUnits(10L, new CreateInvestmentRequest(6L, null), "KEY-CAP"))
                .isInstanceOf(InsufficientUnitsException.class);

        assertThat(property.getAvailableUnits()).isEqualTo(5L);
        verifyNoInteractions(walletService, holdingService);
    }

    @Test
    void propagatesWalletInsufficientBalanceAndSkipsPersistence() {
        Property property = approvedProperty(10L, 100L, 20L, new BigDecimal("500.00"));
        when(currentInvestorProvider.requireAuthenticatedInvestorId()).thenReturn(1L);
        when(investmentRepository.findByInvestorIdAndIdempotencyKey(1L, "KEY-BAL")).thenReturn(Optional.empty());
        when(propertyRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(property));
        doThrow(new InsufficientBalanceException("Insufficient balance"))
                .when(walletService).debitForInvestment(eq(1L), any(), any());

        assertThatThrownBy(() -> investmentService.purchaseUnits(10L, new CreateInvestmentRequest(4L, null), "KEY-BAL"))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(property.getAvailableUnits()).isEqualTo(20L);
        verify(investmentRepository, never()).saveAndFlush(any());
        verify(holdingService, never()).recordPurchase(anyLong(), anyLong(), anyLong());
    }

    @Test
    void returnsReplayForMatchingIdempotencyKeyAndRejectsMismatchedParameters() {
        Investment existing = new Investment(
                1L, 10L, 5L, new BigDecimal("500.00"), InvestmentStatus.COMPLETED, "IDEM-1");
        Property property = approvedProperty(10L, 100L, 95L, new BigDecimal("100.00"));

        when(currentInvestorProvider.requireAuthenticatedInvestorId()).thenReturn(1L);
        when(investmentRepository.findByInvestorIdAndIdempotencyKey(1L, "IDEM-1"))
                .thenReturn(Optional.of(existing));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(holdingRepository.findByInvestorIdAndPropertyId(1L, 10L))
                .thenReturn(Optional.of(new Holding(1L, 10L, 5L)));

        InvestmentPurchaseResult replay = investmentService.purchaseUnits(
                10L, new CreateInvestmentRequest(5L, null), "IDEM-1");
        assertThat(replay.created()).isFalse();
        assertThat(replay.response().idempotentReplay()).isTrue();
        assertThat(replay.response().amount()).isEqualByComparingTo("500.00");

        assertThatThrownBy(() -> investmentService.purchaseUnits(
                10L, new CreateInvestmentRequest(6L, null), "IDEM-1"))
                .isInstanceOf(DuplicateIdempotencyKeyException.class);
        assertThatThrownBy(() -> investmentService.purchaseUnits(
                11L, new CreateInvestmentRequest(5L, null), "IDEM-1"))
                .isInstanceOf(DuplicateIdempotencyKeyException.class);

        verifyNoInteractions(walletService, holdingService);
    }

    private Property approvedProperty(Long id, long totalUnits, long availableUnits, BigDecimal pricePerUnit) {
        Property property = new Property(
                "Skyline Tower", "Mumbai", totalUnits, availableUnits, pricePerUnit, PropertyStatus.APPROVED);
        property.setId(id);
        return property;
    }
}
