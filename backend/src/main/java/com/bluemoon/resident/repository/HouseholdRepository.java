package com.bluemoon.resident.repository;

import com.bluemoon.resident.entity.Household;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HouseholdRepository extends JpaRepository<Household, Long> {
    Optional<Household> findByApartmentId(Long apartmentId);
    boolean existsByApartmentId(Long apartmentId);

    @Query("""
        SELECT h FROM Household h JOIN FETCH h.apartment a
        WHERE (:keyword IS NULL OR LOWER(h.headOfHousehold) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(a.roomCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(h.phone) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY a.floorNumber, a.roomCode
        """)
    List<Household> search(@Param("keyword") String keyword);

    @Query("SELECT h FROM Household h JOIN FETCH h.apartment WHERE h.id = :id")
    Optional<Household> findByIdWithApartment(@Param("id") Long id);
}
