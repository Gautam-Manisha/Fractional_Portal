package com.realestate.portal.sale;

import static org.assertj.core.api.Assertions.assertThat;

import com.realestate.portal.investment.dto.CreateInvestmentRequest;
import com.realestate.portal.investment.service.InvestmentService;
import com.realestate.portal.ledger.dto.LedgerEntryResponse;
import com.realestate.portal.ledger.entity.LedgerEntryType;
import com.realestate.portal.ledger.service.LedgerService;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.property.repository.PropertyRepository;
import com.realestate.portal.sale.service.SaleService;
import com.realestate.portal.support.FinancialIntegrationTestSupport;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.wallet.service.WalletAccountService;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Runs Member 3's real purchase flow into Member 4's real sale flow, with no mocks.
 * Investments debit wallets through WalletService, and the sale credits them back.
 */
@SpringBootTest
class InvestmentToSaleEndToEndTest extends FinancialIntegrationTestSupport {

    @Autowired
    private InvestmentService investments;

    @Autowired
    private SaleService sales;

    @Autowired
    private WalletAccountService wallets;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private PropertyRepository properties;

    @Test
    void purchasesDebitWalletsAndSaleCreditsThemBackExactlyOnce() {
        User alpha = investor("e2e-alpha");
        User beta = investor("e2e-beta");
        User gamma = investor("e2e-gamma");
        Property property = property("e2e", 100, 100, "1000.00", PropertyStatus.APPROVED);
        Long propertyId = property.getId();

        wallets.deposit(alpha.getId(), new BigDecimal("100000"));
        wallets.deposit(beta.getId(), new BigDecimal("60000"));
        wallets.deposit(gamma.getId(), new BigDecimal("30000"));

        authenticateAs(alpha);
        investments.purchaseUnits(propertyId, new CreateInvestmentRequest(25L, null), "e2e-alpha-" + UUID.randomUUID());
        authenticateAs(beta);
        investments.purchaseUnits(propertyId, new CreateInvestmentRequest(50L, null), "e2e-beta-" + UUID.randomUUID());
        authenticateAs(gamma);
        investments.purchaseUnits(propertyId, new CreateInvestmentRequest(25L, null), "e2e-gamma-" + UUID.randomUUID());

        // Each purchase is units times price: 25,000 / 50,000 / 25,000.
        assertThat(wallets.getWallet(alpha.getId()).balance()).isEqualByComparingTo("75000.00");
        assertThat(wallets.getWallet(beta.getId()).balance()).isEqualByComparingTo("10000.00");
        assertThat(wallets.getWallet(gamma.getId()).balance()).isEqualByComparingTo("5000.00");

        sales.executeSale(propertyId, "e2e-sale-" + UUID.randomUUID(), new BigDecimal("120000"));

        // Alpha owns 25 of 100 units, so the payout is 30,000 and the wallet goes 75,000 -> 105,000.
        assertThat(wallets.getWallet(alpha.getId()).balance()).isEqualByComparingTo("105000.00");
        assertThat(wallets.getWallet(beta.getId()).balance()).isEqualByComparingTo("70000.00");
        assertThat(wallets.getWallet(gamma.getId()).balance()).isEqualByComparingTo("35000.00");

        java.util.List<LedgerEntryResponse> alphaLedger = ledger.listOwnEntries(alpha.getId(), 0, 50);
        assertThat(alphaLedger).extracting(LedgerEntryResponse::type)
                .contains(LedgerEntryType.DEPOSIT, LedgerEntryType.INVESTMENT, LedgerEntryType.SALE_PROCEEDS);
        assertThat(alphaLedger).hasSize(3);

        Property sold = properties.findById(propertyId).orElseThrow();
        assertThat(sold.getStatus()).isEqualTo(PropertyStatus.SOLD);
    }
}
