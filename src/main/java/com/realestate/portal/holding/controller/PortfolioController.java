package com.realestate.portal.holding.controller;

import com.realestate.portal.holding.dto.PortfolioHoldingResponse;
import com.realestate.portal.holding.dto.PortfolioResponse;
import com.realestate.portal.holding.service.HoldingService;
import com.realestate.portal.security.CurrentInvestorProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Portfolio endpoints exposing authenticated investor holdings and ownership percentages.
 */
@RestController
@RequestMapping("/api/portfolio")
public class PortfolioController {

    private final HoldingService holdingService;
    private final CurrentInvestorProvider currentInvestorProvider;

    public PortfolioController(HoldingService holdingService, CurrentInvestorProvider currentInvestorProvider) {
        this.holdingService = holdingService;
        this.currentInvestorProvider = currentInvestorProvider;
    }

    @GetMapping
    public ResponseEntity<PortfolioResponse> getMyPortfolio() {
        Long investorId = currentInvestorProvider.requireAuthenticatedInvestorId();
        return ResponseEntity.ok(holdingService.getPortfolio(investorId));
    }

    @GetMapping("/{propertyId}")
    public ResponseEntity<PortfolioHoldingResponse> getMyPropertyHolding(@PathVariable Long propertyId) {
        Long investorId = currentInvestorProvider.requireAuthenticatedInvestorId();
        return ResponseEntity.ok(holdingService.getPortfolioByProperty(investorId, propertyId));
    }
}
