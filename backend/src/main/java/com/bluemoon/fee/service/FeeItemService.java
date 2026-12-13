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
import java.util.regex.Pattern;

@Service
public class FeeItemService {

    static final Set<String> CATEGORIES = Set.of("SERVICE", "MANAGEMENT", "CONTRIBUTION");
    static final Set<String> BILLING_TYPES = Set.of("MANDATORY_AREA", "VOLUNTARY");

    // Quy định giá theo đề bài (VNĐ/m2/tháng)
    static final BigDecimal SERVICE_MIN = new BigDecimal("2500");
    static final BigDecimal SERVICE_MAX = new BigDecimal("16500");
    static final BigDecimal MANAGEMENT_MIN = new BigDecimal("7000");

    // Phí hằng tháng thu theo tháng ("2026-12"); đợt đóng góp có thể ghi tháng, quý hoặc năm.
    private static final Pattern MONTH = Pattern.compile("\\d{4}-(0[1-9]|1[0-2])");
    private static final Pattern ROUND = Pattern.compile("\\d{4}(-(0[1-9]|1[0-2])|-Q[1-4])?");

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
        checkCycle(category, req.billingCycle(), null);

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
        checkCycle(category, req.billingCycle(), id);

        long count = collectionRepository.countByFeeItemId(id);
        boolean billingChanged = !f.getCategory().equals(category)
                || !f.getBillingType().equals(billingType)
                || f.getUnitPrice().compareTo(req.unitPrice()) != 0;
        if (count > 0 && billingChanged) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể đổi loại, hình thức thu và đơn giá sau khi đã tạo khoản cho các hộ");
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
                    "Không thể xóa khoản thu đã được gán cho các hộ");
        }
        feeItemRepository.delete(f);
    }

    private FeeItem find(Long id) {
        return feeItemRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản thu"));
    }

    private void validate(String category, String billingType, BigDecimal unitPrice) {
        if (!CATEGORIES.contains(category)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại khoản thu không hợp lệ. Cho phép: " + CATEGORIES);
        }
        if (!BILLING_TYPES.contains(billingType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hình thức thu không hợp lệ. Cho phép: " + BILLING_TYPES);
        }
        boolean contribution = category.equals("CONTRIBUTION");
        if (contribution != billingType.equals("VOLUNTARY")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Khoản đóng góp phải là VOLUNTARY; phí dịch vụ và phí quản lý phải là MANDATORY_AREA");
        }
        if (category.equals("SERVICE")
                && (unitPrice.compareTo(SERVICE_MIN) < 0 || unitPrice.compareTo(SERVICE_MAX) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Phí dịch vụ phải từ 2.500 đến 16.500 đ/m2");
        }
        if (category.equals("MANAGEMENT") && unitPrice.compareTo(MANAGEMENT_MIN) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Phí quản lý phải từ 7.000 đ/m2 trở lên");
        }
    }

    /**
     * Phí dịch vụ và phí quản lý phải có tháng thu để thống kê, thông báo thu phí và kiểm tra trùng tìm được,
     * và mỗi tháng chỉ có một khoản mỗi loại: khoản thứ hai sẽ thu tiền mọi hộ hai lần.
     */
    private void checkCycle(String category, String rawCycle, Long excludeId) {
        String cycle = blankToNull(rawCycle);
        boolean contribution = category.equals("CONTRIBUTION");
        if (!contribution) {
            if (cycle == null || !MONTH.matcher(cycle).matches()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Kỳ thu của phí dịch vụ và phí quản lý phải là một tháng, dạng 2026-12");
            }
            if (feeItemRepository.existsForCycle(category, cycle, excludeId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Đã có " + (category.equals("SERVICE") ? "phí dịch vụ" : "phí quản lý") + " cho kỳ " + cycle
                                + ". Mỗi tháng chỉ có một khoản, nếu không các hộ sẽ bị thu hai lần.");
            }
        } else if (cycle != null && !ROUND.matcher(cycle.toUpperCase()).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Kỳ thu của đợt đóng góp phải có dạng 2026-12, 2026-Q4 hoặc 2026");
        }
    }

    private void applyEditable(FeeItem f, FeeItemRequest req) {
        f.setName(req.name().trim());
        String cycle = blankToNull(req.billingCycle());
        f.setBillingCycle(cycle == null ? null : cycle.toUpperCase()); // "2026-q4" -> "2026-Q4"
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
