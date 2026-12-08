package com.bluemoon.resident.repository;

import com.bluemoon.resident.entity.ResidencyChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResidencyChangeRepository extends JpaRepository<ResidencyChange, Long> {
    List<ResidencyChange> findByResidentIdOrderByFromDateDescIdDesc(Long residentId);
}
