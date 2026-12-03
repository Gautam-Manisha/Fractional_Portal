package com.realestate.portal.ledger.service;

import com.realestate.portal.ledger.dto.LedgerEntryResponse;
import com.realestate.portal.ledger.entity.LedgerEntry;
import com.realestate.portal.ledger.entity.LedgerEntryType;
import com.realestate.portal.ledger.repository.LedgerEntryRepository;
import com.realestate.portal.wallet.entity.Wallet;
import com.realestate.portal.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final LedgerEntryRepository entries;
    private final WalletRepository wallets;

    public LedgerService(LedgerEntryRepository entries, WalletRepository wallets) {
        this.entries = entries;
        this.wallets = wallets;
    }

    /** MANDATORY: must join the wallet movement's transaction so the ledger and balance commit together. */
    @Transactional(propagation = Propagation.MANDATORY)
    public LedgerEntry record(Wallet wallet, LedgerEntryType type, BigDecimal signedAmount,
                              String referenceId, String description) {
        return entries.save(new LedgerEntry(wallet.getId(), type, signedAmount, wallet.getBalance(),
                referenceId, description));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean exists(Long walletId, LedgerEntryType type, String referenceId) {
        return entries.existsByWalletIdAndEntryTypeAndReferenceId(walletId, type, referenceId);
    }

    /** Returns only the given investor's entries. The id must come from the authenticated principal. */
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> listOwnEntries(Long investorId, int page, int size) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        Optional<Wallet> wallet = wallets.findByUserId(investorId);
        if (wallet.isEmpty()) {
            return List.of();
        }
        Page<LedgerEntry> page1 = entries.findByWalletId(wallet.get().getId(), pageable);
        return page1.map(LedgerEntryResponse::from).getContent();
    }
}
