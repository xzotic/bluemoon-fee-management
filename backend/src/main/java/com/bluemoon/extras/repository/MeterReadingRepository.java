package com.bluemoon.extras.repository;

import com.bluemoon.extras.entity.MeterReading;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MeterReadingRepository extends JpaRepository<MeterReading, Long> {

    List<MeterReading> findByUtilityTypeAndBillingCycle(String utilityType, String billingCycle);

    /** Chỉ số các tháng trước, mới nhất trước, nên bản ghi đầu tiên của mỗi hộ là lần chốt gần nhất. */
    List<MeterReading> findByUtilityTypeAndBillingCycleLessThanOrderByBillingCycleDesc(String utilityType, String billingCycle);

    /** Chỉ số các tháng sau: chúng tính tiếp từ tháng này nên tháng này không được đổi. */
    List<MeterReading> findByUtilityTypeAndBillingCycleGreaterThan(String utilityType, String billingCycle);

    void deleteByUtilityTypeAndBillingCycle(String utilityType, String billingCycle);
}
