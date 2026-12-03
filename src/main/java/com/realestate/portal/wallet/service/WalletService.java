package com.realestate.portal.wallet.service;

import java.math.BigDecimal;

/**
 * Member 3's investment contract. Kept as a single-method interface on purpose.
 *
 * <ul>
 *   <li>{@code InvestmentService} calls this inside its own {@code @Transactional} boundary
 *       (propagation REQUIRED), so the debit commits or rolls back with the purchase.</li>
 *   <li>Throws {@link com.realestate.portal.common.exception.InsufficientBalanceException} when funds are short.</li>
 *   <li>The implementation must not depend on {@code InvestmentService}. The dependency direction is investment -&gt; wallet.</li>
 * </ul>
 */
public interface WalletService {

    /**
     * Debits {@code amount} from the investor's wallet. Replaying the same {@code referenceId}
     * is a no-op, so a retried purchase never debits twice.
     */
    void debitForInvestment(Long investorId, BigDecimal amount, String referenceId);
}
