package com.bluemoon.resident.repository;

import com.bluemoon.resident.entity.Apartment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApartmentRepository extends JpaRepository<Apartment, Long> {
    Optional<Apartment> findByRoomCode(String roomCode);
    boolean existsByRoomCode(String roomCode);

    @Query("""
        SELECT a FROM Apartment a
        WHERE (:keyword IS NULL OR LOWER(a.roomCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(a.ownerName) LIKE LOWER(CONCAT('%', :keyword, '%')))
          AND (:floor IS NULL OR a.floorNumber = :floor)
          AND (:type IS NULL OR a.apartmentType = :type)
        ORDER BY a.floorNumber, a.roomCode
        """)
    List<Apartment> search(
            @Param("keyword") String keyword,
            @Param("floor") Integer floor,
            @Param("type") String type);
}
