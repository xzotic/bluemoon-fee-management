package com.bluemoon.fee.repository;

import com.bluemoon.fee.entity.FeeCollection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FeeCollectionRepository extends JpaRepository<FeeCollection, Long> {
    List<FeeCollection> findByHouseholdId(Long householdId);
    List<FeeCollection> findByFeeItemId(Long feeItemId);
    List<FeeCollection> findByStatus(String status);
    List<FeeCollection> findByPaidAtIsNotNullOrderByPaidAtDesc();
}