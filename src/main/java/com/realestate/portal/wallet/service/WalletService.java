package com.realestate.portal.wallet.service;

import java.math.BigDecimal;

/**
 * Wallet service contract owned and implemented by Member 4.
 *
 * <p>Integration contract:
 * <ul>
 *   <li>Member 3's {@code InvestmentService} calls {@link #debitForInvestment(Long, BigDecimal, String)}
 *       inside the active Spring {@code @Transactional} boundary (default propagation {@code REQUIRED}).</li>
 *   <li>Member 4's implementation MUST NOT depend on {@code InvestmentService} (strict dependency direction:
 *       {@code investment -> WalletService}).</li>
 *   <li>Member 4's implementation MUST throw {@link com.realestate.portal.common.exception.InsufficientBalanceException}
 *       (or another {@link RuntimeException}) when wallet debit fails so the entire purchase transaction rolls back.</li>
 * </ul>
 */
public interface WalletService {

    /**
     * Debits {@code amount} from {@code investorId}'s wallet for an investment purchase.
     *
     * @param investorId  authenticated investor user ID
     * @param amount      server-calculated total investment amount (positive, BigDecimal)
     * @param referenceId deterministic investment reference ID for ledger correlation
     */
    void debitForInvestment(Long investorId, BigDecimal amount, String referenceId);
}
