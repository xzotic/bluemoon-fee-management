package com.bluemoon.fee.repository;

import com.bluemoon.fee.entity.FeeItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FeeItemRepository extends JpaRepository<FeeItem, Long> {

    /** Another fee of this category already covers this billing cycle (excluding the fee being edited). */
    @Query("""
        SELECT COUNT(f) > 0 FROM FeeItem f
        WHERE f.category = :category AND f.billingCycle = :cycle
          AND (:excludeId IS NULL OR f.id <> :excludeId)
        """)
    boolean existsForCycle(
            @Param("category") String category,
            @Param("cycle") String cycle,
            @Param("excludeId") Long excludeId);

    @Query("""
        SELECT f FROM FeeItem f
        WHERE (:keyword IS NULL OR LOWER(f.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
          AND (:category IS NULL OR f.category = :category)
          AND (:billingType IS NULL OR f.billingType = :billingType)
        ORDER BY f.id DESC
        """)
    List<FeeItem> search(
            @Param("keyword") String keyword,
            @Param("category") String category,
            @Param("billingType") String billingType);
}
