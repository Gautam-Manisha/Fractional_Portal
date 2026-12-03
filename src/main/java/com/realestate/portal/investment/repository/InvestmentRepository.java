package com.realestate.portal.investment.repository;

import com.realestate.portal.investment.entity.Investment;
import com.realestate.portal.investment.entity.InvestmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface InvestmentRepository extends JpaRepository<Investment, Long> {

    Optional<Investment> findByInvestorIdAndIdempotencyKey(Long investorId, String idempotencyKey);

    Optional<Investment> findByIdAndInvestorId(Long id, Long investorId);

    List<Investment> findByInvestorIdOrderByCreatedAtDesc(Long investorId);

    @Query("SELECT COALESCE(SUM(i.amount), 0) FROM Investment i "
            + "WHERE i.investorId = :investorId AND i.propertyId = :propertyId AND i.status = :status")
    BigDecimal sumAmountByInvestorIdAndPropertyIdAndStatus(
            @Param("investorId") Long investorId,
            @Param("propertyId") Long propertyId,
            @Param("status") InvestmentStatus status
    );

    @Query("SELECT i.propertyId, COALESCE(SUM(i.amount), 0) FROM Investment i "
            + "WHERE i.investorId = :investorId AND i.status = :status GROUP BY i.propertyId")
    List<Object[]> sumAmountsByPropertyForInvestor(
            @Param("investorId") Long investorId,
            @Param("status") InvestmentStatus status
    );
}
