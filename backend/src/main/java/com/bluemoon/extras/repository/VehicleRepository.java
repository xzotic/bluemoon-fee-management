package com.bluemoon.extras.repository;

import com.bluemoon.extras.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    @Query("""
        SELECT v FROM Vehicle v
        JOIN FETCH v.household h
        JOIN FETCH h.apartment a
        WHERE (:householdId IS NULL OR h.id = :householdId)
          AND (:vehicleType IS NULL OR v.vehicleType = :vehicleType)
          AND (:keyword IS NULL OR LOWER(v.licensePlate) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(h.headOfHousehold) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(a.roomCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY a.floorNumber, a.roomCode, v.id
        """)
    List<Vehicle> search(
            @Param("householdId") Long householdId,
            @Param("vehicleType") String vehicleType,
            @Param("keyword") String keyword);

    @Query("""
        SELECT v FROM Vehicle v
        JOIN FETCH v.household h
        JOIN FETCH h.apartment a
        WHERE v.id = :id
        """)
    Optional<Vehicle> findByIdWithDetails(@Param("id") Long id);

    boolean existsByLicensePlate(String licensePlate);

    boolean existsByLicensePlateAndIdNot(String licensePlate, Long id);
}
