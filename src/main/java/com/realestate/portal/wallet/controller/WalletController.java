package com.realestate.portal.wallet.controller;

import com.realestate.portal.security.CurrentInvestorProvider;
import com.realestate.portal.wallet.dto.DepositRequest;
import com.realestate.portal.wallet.dto.WalletResponse;
import com.realestate.portal.wallet.service.WalletAccountService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Wallet endpoints always act on the authenticated investor. No user id is accepted from the client. */
@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletAccountService walletService;
    private final CurrentInvestorProvider currentInvestor;

    public WalletController(WalletAccountService walletService, CurrentInvestorProvider currentInvestor) {
        this.walletService = walletService;
        this.currentInvestor = currentInvestor;
    }

    @GetMapping
    public ResponseEntity<WalletResponse> getWallet() {
        return ResponseEntity.ok(walletService.getWallet(currentInvestor.requireAuthenticatedInvestorId()));
    }

    @PostMapping("/deposit")
    public ResponseEntity<WalletResponse> deposit(@Valid @RequestBody DepositRequest request) {
        return ResponseEntity.ok(walletService.deposit(currentInvestor.requireAuthenticatedInvestorId(),
                request.amount()));
    }
}
