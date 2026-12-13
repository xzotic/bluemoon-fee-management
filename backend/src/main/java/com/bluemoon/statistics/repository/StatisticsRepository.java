package com.bluemoon.statistics.repository;

import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.entity.FeePayment;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Truy vấn chỉ đọc của module thống kê trên fee_items, fee_collections và fee_payments.
 * Mỗi bảng gốc một truy vấn FETCH riêng để số tiền không bị nhân lên khi join với các lần nộp.
 */
@Repository
public class StatisticsRepository {

    @PersistenceContext
    private EntityManager entityManager;

    public List<FeeItem> findAllFeeItems() {
        return entityManager.createQuery(
                "SELECT f FROM FeeItem f ORDER BY f.id DESC",
                FeeItem.class
        ).getResultList();
    }

    public List<FeeCollection> findAllCollectionsWithDetails() {
        return entityManager.createQuery(
                """
                SELECT c FROM FeeCollection c
                JOIN FETCH c.feeItem f
                JOIN FETCH c.household h
                JOIN FETCH h.apartment a
                ORDER BY f.id DESC, a.floorNumber ASC, a.roomCode ASC
                """,
                FeeCollection.class
        ).getResultList();
    }

    public List<FeePayment> findAllPaymentsWithDetails() {
        return entityManager.createQuery(
                """
                SELECT p FROM FeePayment p
                JOIN FETCH p.collection c
                JOIN FETCH c.feeItem f
                JOIN FETCH c.household h
                JOIN FETCH h.apartment a
                ORDER BY p.paidAt DESC, p.id DESC
                """,
                FeePayment.class
        ).getResultList();
    }
}
