package com.bluemoon.extras.repository;

import com.bluemoon.extras.entity.MeterReading;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MeterReadingRepository extends JpaRepository<MeterReading, Long> {

    List<MeterReading> findByUtilityTypeAndBillingCycle(String utilityType, String billingCycle);

    /** Readings of earlier months, newest first, so the first one found per household is its last reading. */
    List<MeterReading> findByUtilityTypeAndBillingCycleLessThanOrderByBillingCycleDesc(String utilityType, String billingCycle);

    /** Readings of later months: they continue from this month's index, so this month must not change under them. */
    List<MeterReading> findByUtilityTypeAndBillingCycleGreaterThan(String utilityType, String billingCycle);

    void deleteByUtilityTypeAndBillingCycle(String utilityType, String billingCycle);
}
