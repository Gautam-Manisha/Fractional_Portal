package com.realestate.portal.ledger.dto;

import com.realestate.portal.ledger.entity.LedgerEntry;
import com.realestate.portal.ledger.entity.LedgerEntryType;
import java.math.BigDecimal;
import java.time.Instant;

public record LedgerEntryResponse(
        Long id,
        LedgerEntryType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String referenceId,
        String description,
        Instant createdAt) {

    public static LedgerEntryResponse from(LedgerEntry entry) {
        return new LedgerEntryResponse(entry.getId(), entry.getEntryType(), entry.getAmount(),
                entry.getBalanceAfter(), entry.getReferenceId(), entry.getDescription(), entry.getCreatedAt());
    }
}
