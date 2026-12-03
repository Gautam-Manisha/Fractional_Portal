package com.realestate.portal.wallet.service;

import static com.realestate.portal.wallet.service.WalletSupport.lockOrCreate;
import static com.realestate.portal.wallet.service.WalletSupport.requireReference;

import com.realestate.portal.common.exception.DuplicateSettlementException;
import com.realestate.portal.ledger.entity.LedgerEntryType;
import com.realestate.portal.ledger.service.LedgerService;
import com.realestate.portal.wallet.dto.WalletResponse;
import com.realestate.portal.wallet.entity.Wallet;
import com.realestate.portal.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Wallet operations used by the wallet API and the sale settlement. Member 3 does not use this class. */
@Service
public class WalletAccountService {

    private final WalletRepository wallets;
    private final LedgerService ledger;

    public WalletAccountService(WalletRepository wallets, LedgerService ledger) {
        this.wallets = wallets;
        this.ledger = ledger;
    }

    @Transactional
    public WalletResponse getWallet(Long investorId) {
        Wallet wallet = wallets.findByUserId(investorId)
                .orElseGet(() -> wallets.saveAndFlush(new Wallet(investorId)));
        return WalletResponse.from(wallet);
    }

    @Transactional
    public WalletResponse deposit(Long investorId, BigDecimal rawAmount) {
        BigDecimal amount = MoneyRules.requirePositiveAmount(rawAmount, "amount");
        Wallet wallet = lockOrCreate(wallets, investorId);
        wallet.credit(amount);
        ledger.record(wallet, LedgerEntryType.DEPOSIT, amount, "deposit:" + UUID.randomUUID(), "Wallet deposit");
        return WalletResponse.from(wallet);
    }

    /** A repeated reference is a hard conflict, so the whole sale rolls back rather than skipping the credit. */
    @Transactional
    public void creditSaleProceeds(Long investorId, BigDecimal rawAmount, String referenceId, String description) {
        BigDecimal amount = MoneyRules.requirePositiveAmount(rawAmount, "amount");
        String reference = requireReference(referenceId);
        Wallet wallet = lockOrCreate(wallets, investorId);
        if (ledger.exists(wallet.getId(), LedgerEntryType.SALE_PROCEEDS, reference)) {
            throw new DuplicateSettlementException("Settlement " + reference + " has already been applied");
        }
        wallet.credit(amount);
        ledger.record(wallet, LedgerEntryType.SALE_PROCEEDS, amount, reference, description);
    }
}
