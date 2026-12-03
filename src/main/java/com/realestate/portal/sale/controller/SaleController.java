package com.realestate.portal.sale.controller;

import com.realestate.portal.sale.dto.SaleRequest;
import com.realestate.portal.sale.dto.SaleResponse;
import com.realestate.portal.sale.service.SaleService;
import com.realestate.portal.sale.service.SaleService.SaleOutcome;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 201 when a sale is settled, 200 when an identical retry is replayed.
 * Admin only. Method security is already enabled by SecurityConfig.
 */
@RestController
@RequestMapping("/api/properties/{propertyId}/sales")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SaleResponse> sell(
            @PathVariable Long propertyId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SaleRequest request) {
        SaleOutcome outcome = saleService.executeSale(propertyId, idempotencyKey, request.salePrice());
        HttpStatus status = outcome.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(outcome.response());
    }
}
