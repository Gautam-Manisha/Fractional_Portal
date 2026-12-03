package com.realestate.portal.ledger.repository;

import com.realestate.portal.ledger.entity.LedgerEntry;
import com.realestate.portal.ledger.entity.LedgerEntryType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    boolean existsByWalletIdAndEntryTypeAndReferenceId(Long walletId, LedgerEntryType entryType, String referenceId);

    Page<LedgerEntry> findByWalletId(Long walletId, Pageable pageable);
}
