package com.bluemoon.fee.repository;

import com.bluemoon.fee.entity.FeeItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FeeItemRepository extends JpaRepository<FeeItem, Long> {
    List<FeeItem> findByBillingType(String billingType);
    List<FeeItem> findByCategory(String category);
}