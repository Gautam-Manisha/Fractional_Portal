package com.realestate.portal.sale.repository;

import com.realestate.portal.sale.entity.PropertySale;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PropertySaleRepository extends JpaRepository<PropertySale, Long> {

    Optional<PropertySale> findByIdempotencyKey(String idempotencyKey);
}
