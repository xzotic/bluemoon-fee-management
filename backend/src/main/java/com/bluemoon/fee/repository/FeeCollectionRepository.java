package com.bluemoon.fee.repository;

import com.bluemoon.fee.entity.FeeCollection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FeeCollectionRepository extends JpaRepository<FeeCollection, Long> {

    @Query("""
        SELECT c FROM FeeCollection c
        JOIN FETCH c.feeItem f
        JOIN FETCH c.household h
        JOIN FETCH h.apartment a
        WHERE (:feeItemId IS NULL OR f.id = :feeItemId)
          AND (:householdId IS NULL OR h.id = :householdId)
          AND (:status IS NULL OR c.status = :status)
          AND (:keyword IS NULL OR LOWER(f.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(h.headOfHousehold) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(a.roomCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY f.id DESC, a.floorNumber, a.roomCode
        """)
    List<FeeCollection> search(
            @Param("feeItemId") Long feeItemId,
            @Param("householdId") Long householdId,
            @Param("status") String status,
            @Param("keyword") String keyword);

    @Query("""
        SELECT c FROM FeeCollection c
        JOIN FETCH c.feeItem f
        JOIN FETCH c.household h
        JOIN FETCH h.apartment a
        WHERE c.id = :id
        """)
    Optional<FeeCollection> findByIdWithDetails(@Param("id") Long id);

    /**
     * Same as findByIdWithDetails, but locks the row (SELECT ... FOR UPDATE) until the transaction ends,
     * so two payments recorded at the same moment cannot both pass the "remaining balance" check.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT c FROM FeeCollection c
        JOIN FETCH c.feeItem f
        JOIN FETCH c.household h
        JOIN FETCH h.apartment a
        WHERE c.id = :id
        """)
    Optional<FeeCollection> findByIdForUpdate(@Param("id") Long id);

    boolean existsByFeeItemId(Long feeItemId);

    boolean existsByFeeItemIdAndHouseholdId(Long feeItemId, Long householdId);

    long countByFeeItemId(Long feeItemId);

    /** Households that already have a collection for this fee item. */
    @Query("SELECT c.household.id FROM FeeCollection c WHERE c.feeItem.id = :feeItemId")
    List<Long> findHouseholdIdsByFeeItemId(@Param("feeItemId") Long feeItemId);

    /** Number of collections of every fee item in one query: rows of [feeItemId, count]. */
    @Query("SELECT c.feeItem.id, COUNT(c) FROM FeeCollection c GROUP BY c.feeItem.id")
    List<Object[]> countCollectionsPerFeeItem();
}
