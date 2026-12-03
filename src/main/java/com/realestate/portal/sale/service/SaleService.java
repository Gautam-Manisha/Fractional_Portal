package com.realestate.portal.sale.service;

import com.realestate.portal.common.exception.DuplicateIdempotencyKeyException;
import com.realestate.portal.common.exception.InvalidFinancialOperationException;
import com.realestate.portal.common.exception.PropertyAlreadySoldException;
import com.realestate.portal.common.exception.PropertyNotSaleableException;
import com.realestate.portal.common.exception.ResourceNotFoundException;
import com.realestate.portal.holding.entity.Holding;
import com.realestate.portal.holding.repository.HoldingRepository;
import com.realestate.portal.payout.entity.Payout;
import com.realestate.portal.payout.repository.PayoutRepository;
import com.realestate.portal.payout.service.OwnershipShare;
import com.realestate.portal.payout.service.PayoutAllocation;
import com.realestate.portal.payout.service.PayoutCalculator;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.property.repository.PropertyRepository;
import com.realestate.portal.sale.dto.SaleResponse;
import com.realestate.portal.sale.entity.PropertySale;
import com.realestate.portal.sale.repository.PropertySaleRepository;
import com.realestate.portal.wallet.service.MoneyRules;
import com.realestate.portal.wallet.service.WalletAccountService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settles a property sale as one transaction:
 * lock property, check idempotency, validate, compute payouts from Member 3's holdings,
 * persist sale and payouts, credit each investor wallet with a ledger entry, mark the property SOLD.
 * Any failure rolls the whole thing back.
 */
@Service
public class SaleService {

    private static final int MAX_KEY_LENGTH = 128;

    private final PropertyRepository properties;
    private final HoldingRepository holdings;
    private final PropertySaleRepository sales;
    private final PayoutRepository payouts;
    private final WalletAccountService wallets;

    public SaleService(PropertyRepository properties, HoldingRepository holdings, PropertySaleRepository sales,
                       PayoutRepository payouts, WalletAccountService wallets) {
        this.properties = properties;
        this.holdings = holdings;
        this.sales = sales;
        this.payouts = payouts;
        this.wallets = wallets;
    }

    /** created = false means this request replayed a previously settled sale with the same key. */
    public record SaleOutcome(SaleResponse response, boolean created) {
    }

    @Transactional
    public SaleOutcome executeSale(Long propertyId, String rawIdempotencyKey, BigDecimal rawSalePrice) {
        String idempotencyKey = requireIdempotencyKey(rawIdempotencyKey);
        BigDecimal salePrice = MoneyRules.requirePositiveAmount(rawSalePrice, "salePrice");

        // Lock first. The same row lock serialises Member 3's purchases and this sale.
        Property property = properties.findByIdForUpdate(propertyId)
                .orElseThrow(() -> new ResourceNotFoundException("Property not found with id: " + propertyId));

        Optional<PropertySale> existing = sales.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), propertyId, salePrice);
        }

        if (property.getStatus() == PropertyStatus.SOLD) {
            throw new PropertyAlreadySoldException("Property " + propertyId + " has already been sold");
        }
        long availableUnits = property.getAvailableUnits();
        if (property.getStatus() != PropertyStatus.APPROVED || availableUnits != 0L) {
            throw new PropertyNotSaleableException("Property " + propertyId
                    + " must be APPROVED and fully subscribed before it can be sold");
        }

        List<OwnershipShare> shares = holdings.findByPropertyIdOrderByIdAsc(propertyId).stream()
                .filter(holding -> holding.getUnitsOwned() != null && holding.getUnitsOwned() > 0)
                .map(SaleService::toShare)
                .toList();
        List<PayoutAllocation> allocations =
                PayoutCalculator.allocate(salePrice, property.getTotalUnits(), shares);

        PropertySale sale = sales.saveAndFlush(new PropertySale(propertyId, idempotencyKey, salePrice));

        // Allocations arrive ordered by investor id, so wallets are locked in a consistent order.
        List<Payout> created = new ArrayList<>(allocations.size());
        for (PayoutAllocation allocation : allocations) {
            String reference = "sale:" + sale.getId() + ":investor:" + allocation.investorId();
            created.add(payouts.save(new Payout(sale.getId(), allocation.investorId(), allocation.units(),
                    allocation.amount(), reference)));
            wallets.creditSaleProceeds(allocation.investorId(), allocation.amount(), reference,
                    "Sale payout for property " + propertyId);
        }

        property.setStatus(PropertyStatus.SOLD);
        properties.saveAndFlush(property);
        return new SaleOutcome(SaleResponse.of(sale, created), true);
    }

    private SaleOutcome replay(PropertySale sale, Long propertyId, BigDecimal salePrice) {
        if (!sale.getPropertyId().equals(propertyId) || sale.getSalePrice().compareTo(salePrice) != 0) {
            throw new DuplicateIdempotencyKeyException(
                    "Idempotency key was already used for a different sale request");
        }
        return new SaleOutcome(
                SaleResponse.of(sale, payouts.findBySaleIdOrderByInvestorIdAsc(sale.getId())), false);
    }

    private static OwnershipShare toShare(Holding holding) {
        return new OwnershipShare(holding.getInvestorId(), holding.getUnitsOwned());
    }

    private static String requireIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new InvalidFinancialOperationException("IDEMPOTENCY_KEY_REQUIRED",
                    "Idempotency-Key header is required");
        }
        String trimmed = key.trim();
        if (trimmed.length() > MAX_KEY_LENGTH) {
            throw new InvalidFinancialOperationException("INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be at most " + MAX_KEY_LENGTH + " characters");
        }
        return trimmed;
    }
}
