package com.realestate.portal.investment.service;

import com.realestate.portal.common.exception.DuplicateIdempotencyKeyException;
import com.realestate.portal.common.exception.InsufficientUnitsException;
import com.realestate.portal.common.exception.InvalidInvestmentException;
import com.realestate.portal.common.exception.PropertyNotInvestableException;
import com.realestate.portal.common.exception.ResourceNotFoundException;
import com.realestate.portal.holding.entity.Holding;
import com.realestate.portal.holding.repository.HoldingRepository;
import com.realestate.portal.holding.service.HoldingService;
import com.realestate.portal.holding.service.OwnershipCalculationService;
import com.realestate.portal.investment.dto.CreateInvestmentRequest;
import com.realestate.portal.investment.dto.InvestmentPurchaseResult;
import com.realestate.portal.investment.dto.InvestmentResponse;
import com.realestate.portal.investment.entity.Investment;
import com.realestate.portal.investment.entity.InvestmentStatus;
import com.realestate.portal.investment.repository.InvestmentRepository;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.property.repository.PropertyRepository;
import com.realestate.portal.security.CurrentInvestorProvider;
import com.realestate.portal.wallet.service.WalletService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Coordinates atomic fractional property unit purchases, idempotency, holdings updates,
 * and transactional wallet debit calls.
 */
@Service
public class InvestmentService {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final InvestmentRepository investmentRepository;
    private final PropertyRepository propertyRepository;
    private final HoldingRepository holdingRepository;
    private final HoldingService holdingService;
    private final OwnershipCalculationService ownershipCalculationService;
    private final WalletService walletService;
    private final CurrentInvestorProvider currentInvestorProvider;

    public InvestmentService(
            InvestmentRepository investmentRepository,
            PropertyRepository propertyRepository,
            HoldingRepository holdingRepository,
            HoldingService holdingService,
            OwnershipCalculationService ownershipCalculationService,
            WalletService walletService,
            CurrentInvestorProvider currentInvestorProvider
    ) {
        this.investmentRepository = investmentRepository;
        this.propertyRepository = propertyRepository;
        this.holdingRepository = holdingRepository;
        this.holdingService = holdingService;
        this.ownershipCalculationService = ownershipCalculationService;
        this.walletService = walletService;
        this.currentInvestorProvider = currentInvestorProvider;
    }

    /**
     * Executes an atomic, idempotent fractional unit purchase.
     *
     * <p>Transaction sequence (default propagation {@code REQUIRED}):
     * <ol>
     *   <li>Resolve and verify authenticated investor</li>
     *   <li>Validate units and idempotency key</li>
     *   <li>Fast-path check for existing idempotency key</li>
     *   <li>Acquire {@code PESSIMISTIC_WRITE} lock on Property</li>
     *   <li>Re-check idempotency key inside lock to close concurrent duplicate-key races</li>
     *   <li>Verify property is {@link PropertyStatus#APPROVED} and has sufficient available units</li>
     *   <li>Compute {@code amount = pricePerUnit * units} server-side using {@link BigDecimal}</li>
     *   <li>Invoke {@link WalletService#debitForInvestment(Long, BigDecimal, String)} in the same transaction</li>
     *   <li>Persist {@link Investment}, upsert {@link Holding}, decrement {@code Property.availableUnits}</li>
     * </ol>
     */
    @Transactional
    public InvestmentPurchaseResult purchaseUnits(
            Long propertyId,
            CreateInvestmentRequest request,
            String idempotencyKeyHeader
    ) {
        Long investorId = currentInvestorProvider.requireAuthenticatedInvestorId();
        if (propertyId == null || propertyId <= 0) {
            throw new InvalidInvestmentException("Property ID must be positive");
        }
        if (request == null || request.getUnits() == null || request.getUnits() <= 0) {
            throw new InvalidInvestmentException("Requested units must be greater than zero");
        }

        long requestedUnits = request.getUnits();
        String idempotencyKey = resolveIdempotencyKey(request.getIdempotencyKey(), idempotencyKeyHeader);

        // Fast-path replay check before acquiring row locks
        Optional<Investment> existingBeforeLock = investmentRepository.findByInvestorIdAndIdempotencyKey(
                investorId, idempotencyKey);
        if (existingBeforeLock.isPresent()) {
            return buildReplayResult(existingBeforeLock.get(), propertyId, requestedUnits, idempotencyKey);
        }

        // Acquire pessimistic write lock on the Property row to enforce an atomic cap on units sold
        Property property = propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(() -> new ResourceNotFoundException("Property not found with id: " + propertyId));

        // Second-pass idempotency check inside the lock handles concurrent identical requests
        Optional<Investment> existingInsideLock = investmentRepository.findByInvestorIdAndIdempotencyKey(
                investorId, idempotencyKey);
        if (existingInsideLock.isPresent()) {
            return buildReplayResult(existingInsideLock.get(), propertyId, requestedUnits, idempotencyKey);
        }

        validateInvestableProperty(property, requestedUnits);

        BigDecimal amount = calculateInvestmentAmount(property.getPricePerUnit(), requestedUnits);
        String walletReferenceId = buildWalletReference(investorId, propertyId, idempotencyKey);

        // Participates in the same @Transactional database boundary; failure rolls back everything
        walletService.debitForInvestment(investorId, amount, walletReferenceId);

        Investment investment = investmentRepository.saveAndFlush(new Investment(
                investorId,
                propertyId,
                requestedUnits,
                amount,
                InvestmentStatus.COMPLETED,
                idempotencyKey
        ));

        Holding holding = holdingService.recordPurchase(investorId, propertyId, requestedUnits);

        property.setAvailableUnits(property.getAvailableUnits() - requestedUnits);
        propertyRepository.saveAndFlush(property);

        BigDecimal ownershipPercentage = ownershipCalculationService.calculateOwnershipPercentage(
                holding.getUnitsOwned(), property.getTotalUnits());

        InvestmentResponse response = toInvestmentResponse(
                investment,
                property,
                false,
                holding.getUnitsOwned(),
                ownershipPercentage
        );
        return new InvestmentPurchaseResult(response, true);
    }

    @Transactional(readOnly = true)
    public List<InvestmentResponse> getMyInvestments() {
        Long investorId = currentInvestorProvider.requireAuthenticatedInvestorId();
        List<Investment> investments = investmentRepository.findByInvestorIdOrderByCreatedAtDesc(investorId);
        if (investments.isEmpty()) {
            return List.of();
        }

        List<Long> propertyIds = investments.stream().map(Investment::getPropertyId).distinct().toList();
        Map<Long, Property> propertiesById = propertyRepository.findAllById(propertyIds).stream()
                .collect(Collectors.toMap(Property::getId, Function.identity()));
        Map<Long, Holding> holdingsByPropertyId = holdingRepository.findByInvestorIdOrderByUpdatedAtDesc(investorId)
                .stream()
                .collect(Collectors.toMap(Holding::getPropertyId, Function.identity()));

        return investments.stream()
                .map(inv -> {
                    Property prop = propertiesById.get(inv.getPropertyId());
                    Holding holding = holdingsByPropertyId.get(inv.getPropertyId());
                    long ownedUnits = holding != null ? holding.getUnitsOwned() : 0L;
                    return toInvestmentResponse(
                            inv, prop, false, ownedUnits, calculateOwnershipPercentage(ownedUnits, prop));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public InvestmentResponse getMyInvestment(Long investmentId) {
        Long investorId = currentInvestorProvider.requireAuthenticatedInvestorId();
        Investment investment = investmentRepository.findByIdAndInvestorId(investmentId, investorId)
                .orElseThrow(() -> new ResourceNotFoundException("Investment not found with id: " + investmentId));
        Property property = propertyRepository.findById(investment.getPropertyId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Property not found with id: " + investment.getPropertyId()));
        long ownedUnits = holdingRepository.findByInvestorIdAndPropertyId(investorId, property.getId())
                .map(Holding::getUnitsOwned)
                .orElse(0L);
        return toInvestmentResponse(
                investment, property, false, ownedUnits, calculateOwnershipPercentage(ownedUnits, property));
    }

    private InvestmentPurchaseResult buildReplayResult(
            Investment existing,
            Long requestedPropertyId,
            long requestedUnits,
            String idempotencyKey
    ) {
        if (!existing.getPropertyId().equals(requestedPropertyId)
                || !existing.getUnits().equals(requestedUnits)) {
            throw new DuplicateIdempotencyKeyException(
                    "Idempotency key '" + idempotencyKey + "' was already used with different investment parameters");
        }
        Property property = propertyRepository.findById(existing.getPropertyId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Property not found with id: " + existing.getPropertyId()));
        long ownedUnits = holdingRepository.findByInvestorIdAndPropertyId(
                        existing.getInvestorId(), existing.getPropertyId())
                .map(Holding::getUnitsOwned)
                .orElse(0L);
        InvestmentResponse response = toInvestmentResponse(
                existing, property, true, ownedUnits, calculateOwnershipPercentage(ownedUnits, property));
        return new InvestmentPurchaseResult(response, false);
    }

    private BigDecimal calculateOwnershipPercentage(long ownedUnits, Property property) {
        if (property == null || ownedUnits <= 0) {
            return BigDecimal.ZERO.setScale(OwnershipCalculationService.PERCENTAGE_SCALE, RoundingMode.HALF_UP);
        }
        return ownershipCalculationService.calculateOwnershipPercentage(ownedUnits, property.getTotalUnits());
    }

    private void validateInvestableProperty(Property property, long requestedUnits) {
        if (property.getStatus() != PropertyStatus.APPROVED) {
            throw new PropertyNotInvestableException(
                    "Property " + property.getId() + " is not open for investment (status: " + property.getStatus() + ")");
        }
        Long availableUnits = property.getAvailableUnits();
        if (availableUnits == null || availableUnits < requestedUnits) {
            throw new InsufficientUnitsException(
                    "Insufficient available units for property " + property.getId()
                            + ": requested=" + requestedUnits + ", available=" + availableUnits);
        }
    }

    private BigDecimal calculateInvestmentAmount(BigDecimal pricePerUnit, long requestedUnits) {
        if (pricePerUnit == null || pricePerUnit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidInvestmentException("Property unit price must be greater than zero");
        }
        BigDecimal amount = pricePerUnit
                .multiply(BigDecimal.valueOf(requestedUnits))
                .setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidInvestmentException("Calculated investment amount must be positive");
        }
        return amount;
    }

    private String resolveIdempotencyKey(String bodyKey, String headerKey) {
        String normalizedBody = normalize(bodyKey);
        String normalizedHeader = normalize(headerKey);
        if (normalizedBody != null && normalizedHeader != null && !normalizedBody.equals(normalizedHeader)) {
            throw new InvalidInvestmentException("Idempotency-Key header does not match request body idempotencyKey");
        }
        String resolved = normalizedHeader != null ? normalizedHeader : normalizedBody;
        if (resolved == null) {
            throw new InvalidInvestmentException("Idempotency-Key header or idempotencyKey is required");
        }
        if (resolved.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new InvalidInvestmentException("Idempotency key must not exceed " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        return resolved;
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String buildWalletReference(Long investorId, Long propertyId, String idempotencyKey) {
        return "INV-" + investorId + "-" + propertyId + "-" + idempotencyKey;
    }

    private InvestmentResponse toInvestmentResponse(
            Investment investment,
            Property property,
            boolean idempotentReplay,
            long holdingUnitsOwned,
            BigDecimal ownershipPercentage
    ) {
        return new InvestmentResponse(
                investment.getId(),
                investment.getInvestorId(),
                investment.getPropertyId(),
                property != null ? property.getName() : null,
                investment.getUnits(),
                property != null ? property.getPricePerUnit() : null,
                investment.getAmount(),
                investment.getStatus(),
                investment.getIdempotencyKey(),
                idempotentReplay,
                holdingUnitsOwned,
                ownershipPercentage,
                investment.getCreatedAt()
        );
    }
}
