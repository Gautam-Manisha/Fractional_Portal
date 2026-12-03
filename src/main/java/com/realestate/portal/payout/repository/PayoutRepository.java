package com.realestate.portal.payout.repository;

import com.realestate.portal.payout.entity.Payout;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayoutRepository extends JpaRepository<Payout, Long> {

    List<Payout> findBySaleIdOrderByInvestorIdAsc(Long saleId);
}
