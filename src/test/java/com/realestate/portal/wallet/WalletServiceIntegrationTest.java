package com.realestate.portal.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.realestate.portal.common.exception.InsufficientBalanceException;
import com.realestate.portal.common.exception.InvalidFinancialOperationException;
import com.realestate.portal.ledger.dto.LedgerEntryResponse;
import com.realestate.portal.ledger.entity.LedgerEntryType;
import com.realestate.portal.ledger.service.LedgerService;
import com.realestate.portal.support.FinancialIntegrationTestSupport;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.wallet.service.WalletAccountService;
import com.realestate.portal.wallet.service.WalletService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class WalletServiceIntegrationTest extends FinancialIntegrationTestSupport {

    @Autowired
    private WalletService wallets;

    @Autowired
    private WalletAccountService accounts;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private TransactionTemplate transactions;

    @Test
    void getWalletCreatesZeroBalanceWallet() {
        User alice = investor("zero");
        assertThat(accounts.getWallet(alice.getId()).balance()).isEqualByComparingTo("0.00");
    }

    @Test
    void depositCreditsBalanceAndWritesDepositLedgerEntry() {
        User alice = investor("deposit");

        assertThat(accounts.deposit(alice.getId(), new BigDecimal("50000")).balance())
                .isEqualByComparingTo("50000.00");

        List<LedgerEntryResponse> entries = ledger.listOwnEntries(alice.getId(), 0, 10);
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).type()).isEqualTo(LedgerEntryType.DEPOSIT);
        assertThat(entries.get(0).amount()).isEqualByComparingTo("50000.00");
        assertThat(entries.get(0).balanceAfter()).isEqualByComparingTo("50000.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5", "10.001"})
    void rejectsZeroNegativeAndOverPreciseDeposits(String amount) {
        User alice = investor("badamount");
        assertThatThrownBy(() -> accounts.deposit(alice.getId(), new BigDecimal(amount)))
                .isInstanceOf(InvalidFinancialOperationException.class);
    }

    @Test
    void investmentDebitReducesBalanceAndRecordsNegativeLedgerEntry() {
        User alice = investor("invest");
        accounts.deposit(alice.getId(), new BigDecimal("100000"));

        wallets.debitForInvestment(alice.getId(), new BigDecimal("20000"), "investment:1");

        assertThat(accounts.getWallet(alice.getId()).balance()).isEqualByComparingTo("80000.00");
        LedgerEntryResponse debit = ledger.listOwnEntries(alice.getId(), 0, 10).stream()
                .filter(e -> e.type() == LedgerEntryType.INVESTMENT)
                .findFirst()
                .orElseThrow();
        assertThat(debit.amount()).isEqualByComparingTo("-20000.00");
        assertThat(debit.referenceId()).isEqualTo("investment:1");
    }

    @Test
    void investmentDebitRejectsInsufficientBalanceWithoutChangingWallet() {
        User alice = investor("poor");
        accounts.deposit(alice.getId(), new BigDecimal("1000"));

        assertThatThrownBy(() -> wallets.debitForInvestment(alice.getId(), new BigDecimal("5000"), "investment:2"))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(accounts.getWallet(alice.getId()).balance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void replayedInvestmentReferenceIsNotDebitedTwice() {
        User alice = investor("replay");
        accounts.deposit(alice.getId(), new BigDecimal("100000"));

        wallets.debitForInvestment(alice.getId(), new BigDecimal("20000"), "investment:3");
        wallets.debitForInvestment(alice.getId(), new BigDecimal("20000"), "investment:3");

        assertThat(accounts.getWallet(alice.getId()).balance()).isEqualByComparingTo("80000.00");
    }

    @Test
    void investmentDebitRollsBackWhenEnclosingTransactionFails() {
        User alice = investor("rollback");
        accounts.deposit(alice.getId(), new BigDecimal("100000"));

        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            wallets.debitForInvestment(alice.getId(), new BigDecimal("20000"), "investment:4");
            throw new IllegalStateException("simulated failure after debit");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(accounts.getWallet(alice.getId()).balance()).isEqualByComparingTo("100000.00");
        assertThat(ledger.listOwnEntries(alice.getId(), 0, 10))
                .extracting(LedgerEntryResponse::type)
                .doesNotContain(LedgerEntryType.INVESTMENT);
    }

    @Test
    void ledgerReturnsOnlyTheOwnersEntries() {
        User alice = investor("scopeA");
        User bob = investor("scopeB");
        accounts.deposit(alice.getId(), new BigDecimal("1000"));
        accounts.deposit(bob.getId(), new BigDecimal("5000"));

        List<LedgerEntryResponse> mine = ledger.listOwnEntries(alice.getId(), 0, 20);
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).amount()).isEqualByComparingTo("1000.00");
        assertThat(ledger.listOwnEntries(-1L, 0, 20)).isEmpty();
    }
}
