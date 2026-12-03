package com.realestate.portal.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import com.realestate.portal.common.exception.DuplicateIdempotencyKeyException;
import com.realestate.portal.common.exception.DuplicateSettlementException;
import com.realestate.portal.common.exception.InvalidFinancialOperationException;
import com.realestate.portal.common.exception.PayoutCalculationException;
import com.realestate.portal.common.exception.PropertyAlreadySoldException;
import com.realestate.portal.common.exception.PropertyNotSaleableException;
import com.realestate.portal.common.exception.ResourceNotFoundException;
import com.realestate.portal.ledger.dto.LedgerEntryResponse;
import com.realestate.portal.ledger.entity.LedgerEntryType;
import com.realestate.portal.ledger.service.LedgerService;
import com.realestate.portal.payout.dto.PayoutResponse;
import com.realestate.portal.payout.repository.PayoutRepository;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.sale.repository.PropertySaleRepository;
import com.realestate.portal.sale.service.SaleService;
import com.realestate.portal.sale.service.SaleService.SaleOutcome;
import com.realestate.portal.support.FinancialIntegrationTestSupport;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.wallet.service.WalletAccountService;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest
class SaleServiceIntegrationTest extends FinancialIntegrationTestSupport {

    private static final BigDecimal SALE_PRICE = new BigDecimal("120000");

    @Autowired
    private SaleService sales;

    @Autowired
    private WalletAccountService wallets;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private PayoutRepository payoutRepository;

    @Autowired
    private PropertySaleRepository saleRepository;

    @MockitoSpyBean
    private WalletAccountService walletSpy;

    /** Scenario: 100 units. Alpha holds 25, beta holds 50, gamma holds 25. Fully subscribed and APPROVED. */
    private record Scenario(User alpha, User beta, User gamma, Property property) {
    }

    private Scenario fundedScenario(String label) {
        User alpha = investor(label + "-alpha");
        User beta = investor(label + "-beta");
        User gamma = investor(label + "-gamma");
        Property property = property(label, 100, 0, "1000.00", PropertyStatus.APPROVED);
        holding(alpha.getId(), property.getId(), 25);
        holding(beta.getId(), property.getId(), 50);
        holding(gamma.getId(), property.getId(), 25);
        wallets.deposit(alpha.getId(), new BigDecimal("100000"));
        return new Scenario(alpha, beta, gamma, property);
    }

    private BigDecimal payoutTo(SaleOutcome outcome, Long investorId) {
        return outcome.response().payouts().stream()
                .filter(p -> p.investorId().equals(investorId))
                .map(PayoutResponse::amount)
                .findFirst()
                .orElseThrow();
    }

    private String statusOf(Long propertyId) {
        return jdbc.queryForObject("SELECT status FROM properties WHERE id = ?", String.class, propertyId);
    }

    @Test
    void requiredScenarioSettlesOwnershipPayoutAndCreditsWalletOnce() {
        Scenario s = fundedScenario("scenario");
        String key = UUID.randomUUID().toString();

        SaleOutcome first = sales.executeSale(s.property().getId(), key, SALE_PRICE);

        assertThat(first.created()).isTrue();
        assertThat(payoutTo(first, s.alpha().getId())).isEqualByComparingTo("30000.00");
        assertThat(payoutTo(first, s.beta().getId())).isEqualByComparingTo("60000.00");
        assertThat(payoutTo(first, s.gamma().getId())).isEqualByComparingTo("30000.00");
        assertThat(wallets.getWallet(s.alpha().getId()).balance()).isEqualByComparingTo("130000.00");
        assertThat(payoutRepository.count()).isEqualTo(3);
        assertThat(saleRepository.count()).isEqualTo(1);
        assertThat(statusOf(s.property().getId())).isEqualTo("SOLD");

        // Repeating the identical request must not credit, record, or sell anything again.
        SaleOutcome replay = sales.executeSale(s.property().getId(), key, SALE_PRICE);

        assertThat(replay.created()).isFalse();
        assertThat(replay.response().saleId()).isEqualTo(first.response().saleId());
        assertThat(wallets.getWallet(s.alpha().getId()).balance()).isEqualByComparingTo("130000.00");
        assertThat(payoutRepository.count()).isEqualTo(3);
        assertThat(saleRepository.count()).isEqualTo(1);
        long proceedsEntries = ledger.listOwnEntries(s.alpha().getId(), 0, 50).stream()
                .filter(e -> e.type() == LedgerEntryType.SALE_PROCEEDS)
                .count();
        assertThat(proceedsEntries).isEqualTo(1);
    }

    @Test
    void differentKeyCannotResellAlreadySoldProperty() {
        Scenario s = fundedScenario("resell");
        sales.executeSale(s.property().getId(), "first-" + UUID.randomUUID(), SALE_PRICE);

        assertThatThrownBy(() -> sales.executeSale(s.property().getId(), "second-" + UUID.randomUUID(), SALE_PRICE))
                .isInstanceOf(PropertyAlreadySoldException.class);
        assertThat(saleRepository.count()).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentPriceIsRejected() {
        Scenario s = fundedScenario("reuse");
        String key = UUID.randomUUID().toString();
        sales.executeSale(s.property().getId(), key, SALE_PRICE);

        assertThatThrownBy(() -> sales.executeSale(s.property().getId(), key, new BigDecimal("99000")))
                .isInstanceOf(DuplicateIdempotencyKeyException.class);
    }

    @Test
    void unknownPropertyIsNotFound() {
        assertThatThrownBy(() -> sales.executeSale(-404L, UUID.randomUUID().toString(), SALE_PRICE))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void propertyThatIsNotFullySubscribedCannotBeSold() {
        User alpha = investor("notfunded");
        Property property = property("notfunded", 100, 10, "1000.00", PropertyStatus.APPROVED);
        holding(alpha.getId(), property.getId(), 90);

        assertThatThrownBy(() -> sales.executeSale(property.getId(), UUID.randomUUID().toString(), SALE_PRICE))
                .isInstanceOf(PropertyNotSaleableException.class);
    }

    @Test
    void propertyWithoutApprovedStatusCannotBeSold() {
        User alpha = investor("draft");
        Property property = property("draft", 100, 0, "1000.00", PropertyStatus.DRAFT);
        holding(alpha.getId(), property.getId(), 100);

        assertThatThrownBy(() -> sales.executeSale(property.getId(), UUID.randomUUID().toString(), SALE_PRICE))
                .isInstanceOf(PropertyNotSaleableException.class);
    }

    @Test
    void propertyWithoutHoldingsCannotBeSold() {
        Property property = property("noholdings", 100, 0, "1000.00", PropertyStatus.APPROVED);

        assertThatThrownBy(() -> sales.executeSale(property.getId(), UUID.randomUUID().toString(), SALE_PRICE))
                .isInstanceOfSatisfying(PayoutCalculationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo("NO_VALID_HOLDINGS"));
    }

    @Test
    void missingOrInvalidInputIsRejected() {
        Scenario s = fundedScenario("badinput");
        assertThatThrownBy(() -> sales.executeSale(s.property().getId(), null, SALE_PRICE))
                .isInstanceOf(InvalidFinancialOperationException.class);
        assertThatThrownBy(() -> sales.executeSale(s.property().getId(), "k1", new BigDecimal("-1")))
                .isInstanceOf(InvalidFinancialOperationException.class);
        assertThatThrownBy(() -> sales.executeSale(s.property().getId(), "k2", new BigDecimal("10.005")))
                .isInstanceOf(InvalidFinancialOperationException.class);
    }

    @Test
    void failureMidPayoutRollsBackEveryFinancialChange() {
        Scenario s = fundedScenario("rollback");
        doThrow(new DuplicateSettlementException("injected failure for gamma"))
                .when(walletSpy).creditSaleProceeds(eq(s.gamma().getId()), any(), any(), any());

        assertThatThrownBy(() -> sales.executeSale(s.property().getId(), UUID.randomUUID().toString(), SALE_PRICE))
                .isInstanceOf(DuplicateSettlementException.class);

        // Alpha is credited first in the loop. That credit must roll back with everything else.
        assertThat(wallets.getWallet(s.alpha().getId()).balance()).isEqualByComparingTo("100000.00");
        assertThat(saleRepository.count()).isZero();
        assertThat(payoutRepository.count()).isZero();
        assertThat(statusOf(s.property().getId())).isEqualTo("APPROVED");
    }
}
