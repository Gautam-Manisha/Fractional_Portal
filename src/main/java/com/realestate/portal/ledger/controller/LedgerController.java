package com.realestate.portal.ledger.controller;

import com.realestate.portal.ledger.dto.LedgerEntryResponse;
import com.realestate.portal.ledger.service.LedgerService;
import com.realestate.portal.security.CurrentInvestorProvider;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wallet")
public class LedgerController {

    private final LedgerService ledgerService;
    private final CurrentInvestorProvider currentInvestor;

    public LedgerController(LedgerService ledgerService, CurrentInvestorProvider currentInvestor) {
        this.ledgerService = ledgerService;
        this.currentInvestor = currentInvestor;
    }

    @GetMapping("/ledger")
    public ResponseEntity<List<LedgerEntryResponse>> listLedger(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ledgerService.listOwnEntries(
                currentInvestor.requireAuthenticatedInvestorId(), page, size));
    }
}
