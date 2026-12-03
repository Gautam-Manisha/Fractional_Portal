package com.realestate.portal.property.repository;

import com.realestate.portal.property.entity.Property;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Baseline Property repository contract for Member 2 integration.
 * Provides pessimistic write locking required by Member 3 for atomic unit purchases.
 */
public interface PropertyRepository extends JpaRepository<Property, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Property p WHERE p.id = :id")
    Optional<Property> findByIdForUpdate(@Param("id") Long id);
}
