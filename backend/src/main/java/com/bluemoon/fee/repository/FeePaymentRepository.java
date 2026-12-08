package com.bluemoon.fee.repository;

import com.bluemoon.fee.entity.FeePayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FeePaymentRepository extends JpaRepository<FeePayment, Long> {

    @Query("""
        SELECT p FROM FeePayment p
        JOIN FETCH p.collection c
        JOIN FETCH c.feeItem f
        JOIN FETCH c.household h
        JOIN FETCH h.apartment a
        WHERE (:householdId IS NULL OR h.id = :householdId)
          AND (:feeItemId IS NULL OR f.id = :feeItemId)
        ORDER BY p.paidAt DESC, p.id DESC
        """)
    List<FeePayment> history(
            @Param("householdId") Long householdId,
            @Param("feeItemId") Long feeItemId);

    @Query("""
        SELECT p FROM FeePayment p
        JOIN FETCH p.collection c
        JOIN FETCH c.feeItem f
        JOIN FETCH c.household h
        JOIN FETCH h.apartment a
        WHERE c.id = :collectionId
        ORDER BY p.paidAt DESC, p.id DESC
        """)
    List<FeePayment> findByCollection(@Param("collectionId") Long collectionId);

    boolean existsByCollectionId(Long collectionId);
}
