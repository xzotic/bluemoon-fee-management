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
        WHERE (:roomCode IS NULL OR LOWER(a.roomCode) LIKE LOWER(CONCAT('%', :roomCode, '%')))
          AND (:floor IS NULL OR a.floorNumber = :floor)
          AND (:type IS NULL OR a.apartmentType = :type)
        ORDER BY a.floorNumber, a.roomCode
        """)
    List<Apartment> search(
            @Param("roomCode") String roomCode,
            @Param("floor") Integer floor,
            @Param("type") String type);
}
