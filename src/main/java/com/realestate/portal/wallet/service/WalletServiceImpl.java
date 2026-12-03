package com.realestate.portal.wallet.service;

import static com.realestate.portal.wallet.service.WalletSupport.lockOrCreate;
import static com.realestate.portal.wallet.service.WalletSupport.requireReference;

import com.realestate.portal.ledger.entity.LedgerEntryType;
import com.realestate.portal.ledger.service.LedgerService;
import com.realestate.portal.wallet.entity.Wallet;
import com.realestate.portal.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lock order across the financial modules is property, then wallet. Member 3's purchase and
 * Member 4's sale both follow it, which rules out deadlock between them.
 */
@Service
public class WalletServiceImpl implements WalletService {

    private final WalletRepository wallets;
    private final LedgerService ledger;

    public WalletServiceImpl(WalletRepository wallets, LedgerService ledger) {
        this.wallets = wallets;
        this.ledger = ledger;
    }

    @Override
    @Transactional
    public void debitForInvestment(Long investorId, BigDecimal rawAmount, String referenceId) {
        BigDecimal amount = MoneyRules.requirePositiveAmount(rawAmount, "amount");
        String reference = requireReference(referenceId);
        Wallet wallet = lockOrCreate(wallets, investorId);
        if (ledger.exists(wallet.getId(), LedgerEntryType.INVESTMENT, reference)) {
            return;
        }
        wallet.debit(amount);
        ledger.record(wallet, LedgerEntryType.INVESTMENT, amount.negate(), reference, "Investment debit");
    }
}
