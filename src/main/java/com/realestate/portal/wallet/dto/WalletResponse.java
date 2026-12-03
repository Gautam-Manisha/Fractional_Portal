package com.realestate.portal.wallet.dto;

import com.realestate.portal.wallet.entity.Wallet;
import java.math.BigDecimal;
import java.time.Instant;

public record WalletResponse(Long investorId, BigDecimal balance, Instant updatedAt) {

    public static WalletResponse from(Wallet wallet) {
        return new WalletResponse(wallet.getUserId(), wallet.getBalance(), wallet.getUpdatedAt());
    }
}
