package com.realestate.portal.holding.repository;

import com.realestate.portal.holding.entity.Holding;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, Long> {

    Optional<Holding> findByInvestorIdAndPropertyId(Long investorId, Long propertyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM Holding h WHERE h.investorId = :investorId AND h.propertyId = :propertyId")
    Optional<Holding> findByInvestorIdAndPropertyIdForUpdate(
            @Param("investorId") Long investorId,
            @Param("propertyId") Long propertyId
    );

    List<Holding> findByInvestorIdOrderByUpdatedAtDesc(Long investorId);

    List<Holding> findByPropertyIdOrderByIdAsc(Long propertyId);
}
