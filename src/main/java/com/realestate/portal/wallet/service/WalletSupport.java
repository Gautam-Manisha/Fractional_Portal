package com.realestate.portal.wallet.service;

import com.realestate.portal.common.exception.InvalidFinancialOperationException;
import com.realestate.portal.common.exception.ResourceNotFoundException;
import com.realestate.portal.wallet.entity.Wallet;
import com.realestate.portal.wallet.repository.WalletRepository;

/** Helpers shared by the wallet services. Every balance change goes through lockOrCreate. */
final class WalletSupport {

    static final int MAX_REFERENCE_LENGTH = 128;

    private WalletSupport() {
    }

    /** Returns the investor's wallet with a row lock held until the surrounding transaction ends. */
    static Wallet lockOrCreate(WalletRepository wallets, Long investorId) {
        if (investorId == null) {
            throw new ResourceNotFoundException("Investor id is required to resolve a wallet");
        }
        if (wallets.findByUserId(investorId).isEmpty()) {
            wallets.saveAndFlush(new Wallet(investorId));
        }
        return wallets.findByUserIdForUpdate(investorId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found for investor " + investorId));
    }

    static String requireReference(String referenceId) {
        if (referenceId == null || referenceId.isBlank()) {
            throw new InvalidFinancialOperationException("INVALID_REFERENCE", "referenceId is required");
        }
        String trimmed = referenceId.trim();
        if (trimmed.length() > MAX_REFERENCE_LENGTH) {
            throw new InvalidFinancialOperationException("INVALID_REFERENCE",
                    "referenceId must be at most " + MAX_REFERENCE_LENGTH + " characters");
        }
        return trimmed;
    }
}
