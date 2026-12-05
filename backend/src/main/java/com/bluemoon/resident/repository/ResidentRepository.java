package com.bluemoon.resident.repository;

import com.bluemoon.resident.entity.Resident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ResidentRepository extends JpaRepository<Resident, Long> {

    List<Resident> findByHouseholdId(Long householdId);

    boolean existsByHouseholdId(Long householdId);

    long countByHouseholdId(Long householdId);

    /** Member count of every household in one query: rows of [householdId, count]. */
    @Query("SELECT r.household.id, COUNT(r) FROM Resident r GROUP BY r.household.id")
    List<Object[]> countMembersPerHousehold();

    @Query("""
        SELECT r FROM Resident r
        JOIN FETCH r.household h
        JOIN FETCH h.apartment a
        WHERE h.id = :householdId
        ORDER BY r.fullName
        """)
    List<Resident> findByHouseholdIdWithDetails(@Param("householdId") Long householdId);

    /** How many residents (other than excludeId) already use this ID number. */
    @Query("""
        SELECT COUNT(r) FROM Resident r
        WHERE r.idNumber = :idNumber
          AND (:excludeId IS NULL OR r.id <> :excludeId)
        """)
    long countByIdNumberExcluding(@Param("idNumber") String idNumber, @Param("excludeId") Long excludeId);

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
