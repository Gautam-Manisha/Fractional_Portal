package com.realestate.portal.investment.controller;

import com.realestate.portal.investment.dto.CreateInvestmentRequest;
import com.realestate.portal.investment.dto.InvestmentPurchaseResult;
import com.realestate.portal.investment.dto.InvestmentResponse;
import com.realestate.portal.investment.service.InvestmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for purchasing fractional property units and inspecting investor investments.
 */
@RestController
@RequestMapping("/api")
public class InvestmentController {

    private final InvestmentService investmentService;

    public InvestmentController(InvestmentService investmentService) {
        this.investmentService = investmentService;
    }

    @PostMapping("/properties/{propertyId}/investments")
    public ResponseEntity<InvestmentResponse> createInvestment(
            @PathVariable Long propertyId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateInvestmentRequest request
    ) {
        InvestmentPurchaseResult result = investmentService.purchaseUnits(propertyId, request, idempotencyKey);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.response());
    }

    @GetMapping("/investments")
    public ResponseEntity<List<InvestmentResponse>> listMyInvestments() {
        return ResponseEntity.ok(investmentService.getMyInvestments());
    }

    @GetMapping("/investments/{investmentId}")
    public ResponseEntity<InvestmentResponse> getMyInvestment(@PathVariable Long investmentId) {
        return ResponseEntity.ok(investmentService.getMyInvestment(investmentId));
    }
}
