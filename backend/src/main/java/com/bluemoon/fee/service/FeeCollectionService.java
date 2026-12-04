package com.bluemoon.fee.service;

import com.bluemoon.fee.dto.FeeCollectionRequest;
import com.bluemoon.fee.dto.PaymentRequest;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class FeeCollectionService {

    private final FeeCollectionRepository feeCollectionRepository;
    private final FeeItemService feeItemService;

    @PersistenceContext
    private EntityManager entityManager;

    public FeeCollectionService(
            FeeCollectionRepository feeCollectionRepository,
            FeeItemService feeItemService) {
        this.feeCollectionRepository = feeCollectionRepository;
        this.feeItemService = feeItemService;
    }

    public List<FeeCollection> getCollections(Long householdId, Long feeItemId, String status) {
        if (householdId != null) {
            return feeCollectionRepository.findByHouseholdId(householdId);
        }
        if (feeItemId != null) {
            return feeCollectionRepository.findByFeeItemId(feeItemId);
        }
        if (status != null && !status.isBlank()) {
            return feeCollectionRepository.findByStatus(status);
        }
        return feeCollectionRepository.findAll();
    }

    public List<FeeCollection> getPaymentHistory() {
        return feeCollectionRepository.findByPaidAtIsNotNullOrderByPaidAtDesc();
    }

    @Transactional
    public FeeCollection createCollection(FeeCollectionRequest request) {
        FeeItem feeItem = feeItemService.getFeeItemById(request.getFeeItemId());
        FeeCollection collection = new FeeCollection();
        collection.setFeeItemId(request.getFeeItemId());
        collection.setHouseholdId(request.getHouseholdId());

        if (request.getAmountDue() != null) {
            collection.setAmountDue(request.getAmountDue());
        } else if ("MANDATORY_AREA".equalsIgnoreCase(feeItem.getBillingType())) {
            BigDecimal area = getApartmentAreaByHouseholdId(request.getHouseholdId());
            collection.setAmountDue(area.multiply(feeItem.getUnitPrice()));
        } else {
            collection.setAmountDue(feeItem.getUnitPrice() != null ? feeItem.getUnitPrice() : BigDecimal.ZERO);
        }

        BigDecimal initialPaid = request.getAmountPaid() != null ? request.getAmountPaid() : BigDecimal.ZERO;
        collection.setAmountPaid(initialPaid);
        if (initialPaid.compareTo(BigDecimal.ZERO) > 0) {
            collection.setPaidAt(LocalDateTime.now());
        }
        updateStatus(collection);

        return feeCollectionRepository.save(collection);
    }

    @Transactional
    public FeeCollection recordPayment(Long collectionId, PaymentRequest request) {
        FeeCollection collection = feeCollectionRepository.findById(collectionId)
                .orElseThrow(() -> new RuntimeException("FeeCollection not found: " + collectionId));

        BigDecimal paymentAmount = request.getAmount() != null ? request.getAmount() : BigDecimal.ZERO;
        if (paymentAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero");
        }

        BigDecimal currentPaid = collection.getAmountPaid() != null ? collection.getAmountPaid() : BigDecimal.ZERO;
        collection.setAmountPaid(currentPaid.add(paymentAmount));
        collection.setPaidAt(LocalDateTime.now());
        collection.setCollectedBy(request.getCollectedBy());
        updateStatus(collection);

        return feeCollectionRepository.save(collection);
    }

    public void deleteCollection(Long id) {
        feeCollectionRepository.deleteById(id);
    }

    private BigDecimal getApartmentAreaByHouseholdId(Long householdId) {
        List<?> result = entityManager.createNativeQuery(
                "SELECT a.area_m2 FROM households h JOIN apartments a ON h.apartment_id = a.id WHERE h.id = :householdId")
                .setParameter("householdId", householdId)
                .getResultList();
        if (result.isEmpty() || result.get(0) == null) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(result.get(0).toString());
    }

    private void updateStatus(FeeCollection collection) {
        BigDecimal due = collection.getAmountDue() != null ? collection.getAmountDue() : BigDecimal.ZERO;
        BigDecimal paid = collection.getAmountPaid() != null ? collection.getAmountPaid() : BigDecimal.ZERO;

        if (paid.compareTo(BigDecimal.ZERO) <= 0) {
            collection.setStatus("UNPAID");
        } else if (paid.compareTo(due) >= 0) {
            collection.setStatus("PAID");
        } else {
            collection.setStatus("PARTIAL");
        }
    }
}