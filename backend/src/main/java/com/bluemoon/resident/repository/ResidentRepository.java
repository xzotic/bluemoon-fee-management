package com.bluemoon.resident.repository;

import com.bluemoon.resident.entity.Resident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ResidentRepository extends JpaRepository<Resident, Long> {

    List<Resident> findByHouseholdId(Long householdId);

    @Query("""
        SELECT r FROM Resident r
        JOIN FETCH r.household h
        JOIN FETCH h.apartment a
        WHERE (:keyword IS NULL OR LOWER(r.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(r.idNumber) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(a.roomCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(h.headOfHousehold) LIKE LOWER(CONCAT('%', :keyword, '%')))
          AND (:status IS NULL OR r.residencyStatus = :status)
        ORDER BY a.floorNumber, a.roomCode, r.fullName
        """)
    List<Resident> search(
            @Param("keyword") String keyword,
            @Param("status") String status);

    @Query("SELECT r FROM Resident r JOIN FETCH r.household h JOIN FETCH h.apartment WHERE r.id = :id")
    Optional<Resident> findByIdWithDetails(@Param("id") Long id);
}
