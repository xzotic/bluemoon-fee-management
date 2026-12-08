package com.bluemoon.fee.service;

import com.bluemoon.fee.dto.FeeDtos.*;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.fee.repository.FeeItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FeeItemService {

    static final Set<String> CATEGORIES = Set.of("SERVICE", "MANAGEMENT", "CONTRIBUTION");
    static final Set<String> BILLING_TYPES = Set.of("MANDATORY_AREA", "VOLUNTARY");

    // Price rules from the assignment statement (VND per m2 per month)
    static final BigDecimal SERVICE_MIN = new BigDecimal("2500");
    static final BigDecimal SERVICE_MAX = new BigDecimal("16500");
    static final BigDecimal MANAGEMENT_MIN = new BigDecimal("7000");

    private final FeeItemRepository feeItemRepository;
    private final FeeCollectionRepository collectionRepository;
    private final UserDirectory userDirectory;

    public FeeItemService(
            FeeItemRepository feeItemRepository,
            FeeCollectionRepository collectionRepository,
            UserDirectory userDirectory) {
        this.feeItemRepository = feeItemRepository;
        this.collectionRepository = collectionRepository;
        this.userDirectory = userDirectory;
    }

    @Transactional(readOnly = true)
    public List<FeeItemResponse> list(String keyword, String category, String billingType) {
        String kw = blankToNull(keyword);
        String cat = blankToNull(category) == null ? null : category.trim().toUpperCase();
        String bt = blankToNull(billingType) == null ? null : billingType.trim().toUpperCase();
        List<FeeItem> items = feeItemRepository.search(kw, cat, bt);

        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : collectionRepository.countCollectionsPerFeeItem()) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        Map<Long, String> names = userDirectory.namesOf(items.stream().map(FeeItem::getCreatedBy).toList());
        return items.stream()
                .map(i -> toResponse(i, counts.getOrDefault(i.getId(), 0L), names))
                .toList();
    }

    @Transactional(readOnly = true)
    public FeeItemResponse get(Long id) {
        FeeItem f = find(id);
        return toResponse(f, collectionRepository.countByFeeItemId(id),
                userDirectory.namesOf(Collections.singletonList(f.getCreatedBy())));
    }

    @Transactional
    public FeeItemResponse create(FeeItemRequest req, String username) {
        String category = req.category().trim().toUpperCase();
        String billingType = req.billingType().trim().toUpperCase();
        validate(category, billingType, req.unitPrice());

        FeeItem f = new FeeItem();
        f.setCategory(category);
        f.setBillingType(billingType);
        f.setUnitPrice(req.unitPrice());
        applyEditable(f, req);
        f.setCreatedBy(userDirectory.idOf(username));
        FeeItem saved = feeItemRepository.save(f);
        return toResponse(saved, 0, userDirectory.namesOf(Collections.singletonList(saved.getCreatedBy())));
    }

    @Transactional
    public FeeItemResponse update(Long id, FeeItemRequest req) {
        FeeItem f = find(id);
        String category = req.category().trim().toUpperCase();
        String billingType = req.billingType().trim().toUpperCase();
        validate(category, billingType, req.unitPrice());

        long count = collectionRepository.countByFeeItemId(id);
        boolean billingChanged = !f.getCategory().equals(category)
                || !f.getBillingType().equals(billingType)
                || f.getUnitPrice().compareTo(req.unitPrice()) != 0;
        if (count > 0 && billingChanged) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Category, billing type and unit price cannot be changed after household collections were created");
        }

        f.setCategory(category);
        f.setBillingType(billingType);
        f.setUnitPrice(req.unitPrice());
        applyEditable(f, req);
        FeeItem saved = feeItemRepository.save(f);
        return toResponse(saved, count, userDirectory.namesOf(Collections.singletonList(saved.getCreatedBy())));
    }

    @Transactional
    public void delete(Long id) {
        FeeItem f = find(id);
        if (collectionRepository.existsByFeeItemId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete a fee item that already has household collections");
        }
        feeItemRepository.delete(f);
    }

    private FeeItem find(Long id) {
        return feeItemRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fee item not found"));
    }

    private void validate(String category, String billingType, BigDecimal unitPrice) {
        if (!CATEGORIES.contains(category)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid category. Allowed: " + CATEGORIES);
        }
        if (!BILLING_TYPES.contains(billingType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid billing type. Allowed: " + BILLING_TYPES);
        }
        boolean contribution = category.equals("CONTRIBUTION");
        if (contribution != billingType.equals("VOLUNTARY")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Contributions must be VOLUNTARY; service and management fees must be MANDATORY_AREA");
        }
        if (category.equals("SERVICE")
                && (unitPrice.compareTo(SERVICE_MIN) < 0 || unitPrice.compareTo(SERVICE_MAX) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Service fee must be between 2,500 and 16,500 VND per m2");
        }
        if (category.equals("MANAGEMENT") && unitPrice.compareTo(MANAGEMENT_MIN) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Management fee must be at least 7,000 VND per m2");
        }
    }

    private void applyEditable(FeeItem f, FeeItemRequest req) {
        f.setName(req.name().trim());
        f.setBillingCycle(blankToNull(req.billingCycle()));
        f.setDescription(blankToNull(req.description()));
        f.setDueDate(req.dueDate());
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private FeeItemResponse toResponse(FeeItem f, long collectionCount, Map<Long, String> names) {
        return new FeeItemResponse(
                f.getId(),
                f.getName(),
                f.getCategory(),
                f.getBillingType(),
                f.getUnitPrice(),
                f.getBillingCycle(),
                f.getDescription(),
                f.getDueDate(),
                f.getCreatedBy(),
                f.getCreatedBy() == null ? null : names.get(f.getCreatedBy()),
                f.getCreatedAt(),
                collectionCount
        );
    }
}
