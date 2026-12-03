package com.realestate.portal.holding.service;

import com.realestate.portal.common.exception.ResourceNotFoundException;
import com.realestate.portal.holding.dto.PortfolioHoldingResponse;
import com.realestate.portal.holding.dto.PortfolioResponse;
import com.realestate.portal.holding.entity.Holding;
import com.realestate.portal.holding.repository.HoldingRepository;
import com.realestate.portal.investment.entity.InvestmentStatus;
import com.realestate.portal.investment.repository.InvestmentRepository;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.repository.PropertyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Manages investor fractional holdings and portfolio queries.
 */
@Service
public class HoldingService {

    private final HoldingRepository holdingRepository;
    private final PropertyRepository propertyRepository;
    private final InvestmentRepository investmentRepository;
    private final OwnershipCalculationService ownershipCalculationService;

    public HoldingService(
            HoldingRepository holdingRepository,
            PropertyRepository propertyRepository,
            InvestmentRepository investmentRepository,
            OwnershipCalculationService ownershipCalculationService
    ) {
        this.holdingRepository = holdingRepository;
        this.propertyRepository = propertyRepository;
        this.investmentRepository = investmentRepository;
        this.ownershipCalculationService = ownershipCalculationService;
    }

    /**
     * Creates or increments an investor's holding for a property inside an active purchase transaction.
     */
    @Transactional
    public Holding recordPurchase(Long investorId, Long propertyId, long purchasedUnits) {
        if (purchasedUnits <= 0) {
            throw new IllegalArgumentException("Purchased units must be greater than zero");
        }
        Holding holding = holdingRepository.findByInvestorIdAndPropertyIdForUpdate(investorId, propertyId)
                .map(existing -> {
                    existing.addUnits(purchasedUnits);
                    return existing;
                })
                .orElseGet(() -> new Holding(investorId, propertyId, purchasedUnits));
        return holdingRepository.saveAndFlush(holding);
    }

    @Transactional(readOnly = true)
    public PortfolioResponse getPortfolio(Long investorId) {
        List<Holding> holdings = holdingRepository.findByInvestorIdOrderByUpdatedAtDesc(investorId);
        if (holdings.isEmpty()) {
            return new PortfolioResponse(investorId, 0, 0L, zeroMoney(), List.of());
        }

        List<Long> propertyIds = holdings.stream()
                .map(Holding::getPropertyId)
                .distinct()
                .toList();

        Map<Long, Property> propertiesById = propertyRepository.findAllById(propertyIds).stream()
                .collect(Collectors.toMap(Property::getId, Function.identity()));

        Map<Long, BigDecimal> investedByProperty = loadInvestedAmountsByProperty(investorId);

        List<PortfolioHoldingResponse> items = holdings.stream()
                .map(holding -> {
                    Property property = propertiesById.get(holding.getPropertyId());
                    if (property == null) {
                        throw new ResourceNotFoundException("Property not found with id: " + holding.getPropertyId());
                    }
                    BigDecimal investedAmount = investedByProperty.getOrDefault(holding.getPropertyId(), zeroMoney());
                    return toPortfolioHoldingResponse(holding, property, investedAmount);
                })
                .toList();

        long totalUnitsOwned = items.stream()
                .mapToLong(PortfolioHoldingResponse::unitsOwned)
                .sum();

        BigDecimal totalInvestedAmount = items.stream()
                .map(PortfolioHoldingResponse::investmentAmount)
                .reduce(zeroMoney(), BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return new PortfolioResponse(investorId, items.size(), totalUnitsOwned, totalInvestedAmount, items);
    }

    @Transactional(readOnly = true)
    public PortfolioHoldingResponse getPortfolioByProperty(Long investorId, Long propertyId) {
        Holding holding = holdingRepository.findByInvestorIdAndPropertyId(investorId, propertyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No holding found for investor " + investorId + " on property " + propertyId));

        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ResourceNotFoundException("Property not found with id: " + propertyId));

        BigDecimal investedAmount = investmentRepository.sumAmountByInvestorIdAndPropertyIdAndStatus(
                investorId, propertyId, InvestmentStatus.COMPLETED);

        return toPortfolioHoldingResponse(holding, property, investedAmount);
    }

    private Map<Long, BigDecimal> loadInvestedAmountsByProperty(Long investorId) {
        List<Object[]> rows = investmentRepository.sumAmountsByPropertyForInvestor(investorId, InvestmentStatus.COMPLETED);
        Map<Long, BigDecimal> totals = new HashMap<>();
        for (Object[] row : rows) {
            Long propertyId = (Long) row[0];
            BigDecimal amount = ((BigDecimal) row[1]).setScale(2, RoundingMode.HALF_UP);
            totals.put(propertyId, amount);
        }
        return totals;
    }

    private PortfolioHoldingResponse toPortfolioHoldingResponse(
            Holding holding,
            Property property,
            BigDecimal investedAmount
    ) {
        BigDecimal fraction = ownershipCalculationService.calculateOwnershipFraction(
                holding.getUnitsOwned(), property.getTotalUnits());
        BigDecimal percentage = ownershipCalculationService.calculateOwnershipPercentage(
                holding.getUnitsOwned(), property.getTotalUnits());
        BigDecimal normalizedAmount = (investedAmount == null ? zeroMoney() : investedAmount)
                .setScale(2, RoundingMode.HALF_UP);

        return new PortfolioHoldingResponse(
                holding.getId(),
                property.getId(),
                property.getName(),
                property.getStatus(),
                holding.getUnitsOwned(),
                property.getTotalUnits(),
                property.getAvailableUnits(),
                property.getPricePerUnit(),
                fraction,
                percentage,
                normalizedAmount,
                holding.getCreatedAt(),
                holding.getUpdatedAt()
        );
    }

    private static BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }
}
