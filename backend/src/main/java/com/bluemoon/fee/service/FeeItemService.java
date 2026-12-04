package com.bluemoon.fee.service;

import com.bluemoon.fee.dto.FeeItemRequest;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeItemRepository;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.List;

@Service
public class FeeItemService {

    private final FeeItemRepository feeItemRepository;

    public FeeItemService(FeeItemRepository feeItemRepository) {
        this.feeItemRepository = feeItemRepository;
    }

    public List<FeeItem> getAllFeeItems(String category, String billingType) {
        if (category != null && !category.isBlank()) {
            return feeItemRepository.findByCategory(category);
        }
        if (billingType != null && !billingType.isBlank()) {
            return feeItemRepository.findByBillingType(billingType);
        }
        return feeItemRepository.findAll();
    }

    public FeeItem getFeeItemById(Long id) {
        return feeItemRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("FeeItem not found: " + id));
    }

    public FeeItem createFeeItem(FeeItemRequest request) {
        FeeItem item = new FeeItem();
        item.setName(request.getName());
        item.setCategory(request.getCategory());
        item.setBillingType(request.getBillingType());
        item.setUnitPrice(request.getUnitPrice() != null ? request.getUnitPrice() : BigDecimal.ZERO);
        item.setBillingCycle(request.getBillingCycle());
        item.setDescription(request.getDescription());
        item.setCreatedBy(request.getCreatedBy());
        return feeItemRepository.save(item);
    }

    public FeeItem updateFeeItem(Long id, FeeItemRequest request) {
        FeeItem existing = getFeeItemById(id);
        existing.setName(request.getName());
        existing.setCategory(request.getCategory());
        existing.setBillingType(request.getBillingType());
        existing.setUnitPrice(request.getUnitPrice() != null ? request.getUnitPrice() : BigDecimal.ZERO);
        existing.setBillingCycle(request.getBillingCycle());
        existing.setDescription(request.getDescription());
        return feeItemRepository.save(existing);
    }

    public void deleteFeeItem(Long id) {
        feeItemRepository.deleteById(id);
    }
}