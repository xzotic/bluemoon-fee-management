package com.bluemoon.extras.repository;

import com.bluemoon.extras.entity.UtilityTariff;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UtilityTariffRepository extends JpaRepository<UtilityTariff, Long> {

    List<UtilityTariff> findByUtilityTypeOrderByTierNo(String utilityType);
}
