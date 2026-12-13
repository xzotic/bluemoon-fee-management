package com.bluemoon.fee.service;

import com.bluemoon.fee.dto.FeeDtos.*;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.entity.FeePayment;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.fee.repository.FeeItemRepository;
import com.bluemoon.fee.repository.FeePaymentRepository;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.HouseholdRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FeeCollectionService {

    private final FeeCollectionRepository collectionRepository;
    private final FeePaymentRepository paymentRepository;
    private final FeeItemRepository feeItemRepository;
    private final HouseholdRepository householdRepository;
    private final UserDirectory userDirectory;

    public FeeCollectionService(
            FeeCollectionRepository collectionRepository,
            FeePaymentRepository paymentRepository,
            FeeItemRepository feeItemRepository,
            HouseholdRepository householdRepository,
            UserDirectory userDirectory) {
        this.collectionRepository = collectionRepository;
        this.paymentRepository = paymentRepository;
        this.feeItemRepository = feeItemRepository;
        this.householdRepository = householdRepository;
        this.userDirectory = userDirectory;
    }

    // ---------- Truy vấn ----------

    @Transactional(readOnly = true)
    public List<CollectionResponse> list(Long feeItemId, Long householdId, String status, String keyword) {
        String st = blankToNull(status) == null ? null : status.trim().toUpperCase();
        List<FeeCollection> rows = collectionRepository.search(feeItemId, householdId, st, blankToNull(keyword));
        Map<Long, String> names = userDirectory.namesOf(rows.stream().map(FeeCollection::getCollectedBy).toList());
        return rows.stream().map(c -> toResponse(c, names)).toList();
    }

    /** Từng lần nộp tiền, mới nhất trước. */
    @Transactional(readOnly = true)
    public List<PaymentResponse> history(Long householdId, Long feeItemId) {
        List<FeePayment> rows = paymentRepository.history(householdId, feeItemId);
        Map<Long, String> names = userDirectory.namesOf(rows.stream().map(FeePayment::getCollectedBy).toList());
        return rows.stream().map(p -> toPaymentResponse(p, names)).toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> paymentsOf(Long collectionId) {
        findCollection(collectionId);
        List<FeePayment> rows = paymentRepository.findByCollection(collectionId);
        Map<Long, String> names = userDirectory.namesOf(rows.stream().map(FeePayment::getCollectedBy).toList());
        return rows.stream().map(p -> toPaymentResponse(p, names)).toList();
    }

    /**
     * Thông báo thu phí của một hộ.
     * Có kỳ thu: mọi khoản của kỳ đó. Không có: mọi khoản còn nợ.
     */
    @Transactional(readOnly = true)
    public HouseholdNotice notice(Long householdId, String billingCycle) {
        Household h = householdRepository.findByIdWithApartment(householdId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hộ"));
        String cycle = blankToNull(billingCycle);

        List<NoticeLine> lines = collectionRepository.search(null, householdId, null, null).stream()
                .filter(c -> cycle != null
                        ? cycle.equalsIgnoreCase(c.getFeeItem().getBillingCycle())
                        : remaining(c).signum() > 0)
                .map(this::toLine)
                .toList();

        BigDecimal due = lines.stream().map(NoticeLine::amountDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal paid = lines.stream().map(NoticeLine::amountPaid).reduce(BigDecimal.ZERO, BigDecimal::add);
        var apt = h.getApartment();
        return new HouseholdNotice(
                h.getId(), apt.getRoomCode(), apt.getFloorNumber(), apt.getAreaM2(),
                h.getHeadOfHousehold(), h.getPhone(), cycle, lines, due, paid, due.subtract(paid));
    }

    // ---------- Thao tác ----------

    /** Gán một khoản thu cho một hộ (có thể ghi nhận nộp tiền luôn). */
    @Transactional
    public CollectionResponse create(CollectionCreateRequest req, String username) {
        FeeItem fee = feeItemRepository.findById(req.feeItemId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản thu"));
        Household household = householdRepository.findByIdWithApartment(req.householdId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hộ"));
        if (!FeeItemService.CATEGORIES.contains(fee.getCategory())) {
            // Tiền gửi xe, điện, nước, internet lấy từ xe và hóa đơn (màn hình v2.0),
            // không nhập tay ở đây.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Khoản này được tạo từ màn hình Dịch vụ (xe, điện nước), không gán tay");
        }
        if (collectionRepository.existsByFeeItemIdAndHouseholdId(req.feeItemId(), req.householdId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hộ này đã có khoản thu này");
        }

        BigDecimal due;
        if (isMandatory(fee)) {
            due = areaFee(household, fee);
        } else {
            due = req.amountDue() != null ? req.amountDue() : fee.getUnitPrice();
            if (due == null || due.signum() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nhập số tiền đóng góp");
            }
        }

        FeeCollection saved = collectionRepository.save(newCollection(fee, household, due));
        if (Boolean.TRUE.equals(req.payNow())) {
            applyPayment(saved, due, null, username);
        }
        return toResponse(saved, userDirectory.namesOf(Collections.singletonList(saved.getCollectedBy())));
    }

    /** Tạo số tiền phải nộp của một phí bắt buộc cho mọi hộ. Hộ nào đã có thì bỏ qua. */
    @Transactional
    public GenerateResult generate(Long feeItemId) {
        FeeItem fee = feeItemRepository.findById(feeItemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản thu"));
        if (!isMandatory(fee)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Chỉ phí bắt buộc (theo m2) mới tạo được cho tất cả các hộ. "
                            + "Khoản đóng góp tự nguyện ghi nhận theo từng hộ.");
        }

        List<Household> households = householdRepository.search(null);
        Set<Long> existing = new HashSet<>(collectionRepository.findHouseholdIdsByFeeItemId(feeItemId));
        List<FeeCollection> toCreate = new ArrayList<>();
        for (Household h : households) {
            if (!existing.contains(h.getId())) {
                toCreate.add(newCollection(fee, h, areaFee(h, fee)));
            }
        }
        collectionRepository.saveAll(toCreate);
        return new GenerateResult(feeItemId, fee.getName(), toCreate.size(),
                households.size() - toCreate.size(), households.size());
    }

    /** Ghi nhận nộp tiền (đủ hoặc một phần). Mỗi lần nộp lưu thành một dòng lịch sử. */
    @Transactional
    public CollectionResponse pay(Long collectionId, PaymentRequest req, String username) {
        FeeCollection c = collectionRepository.findByIdForUpdate(collectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản thu của hộ"));
        applyPayment(c, req.amount(), blankToNull(req.note()), username);
        return toResponse(c, userDirectory.namesOf(Collections.singletonList(c.getCollectedBy())));
    }

    /** Chỉ xóa được khoản chưa có lần nộp nào (lịch sử nộp tiền phải giữ lại). */
    @Transactional
    public void delete(Long id) {
        FeeCollection c = findCollection(id);
        if (c.getAmountPaid().signum() > 0 || paymentRepository.existsByCollectionId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể xóa khoản đã có tiền nộp");
        }
        collectionRepository.delete(c);
    }

    // ---------- Hàm phụ ----------

    private void applyPayment(FeeCollection c, BigDecimal amount, String note, String username) {
        if (amount == null || amount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số tiền nộp phải lớn hơn 0");
        }
        BigDecimal remaining = remaining(c);
        if (amount.compareTo(remaining) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Số tiền nộp vượt quá số còn phải nộp: " + remaining.toPlainString());
        }

        LocalDateTime now = LocalDateTime.now();
        Long userId = userDirectory.idOf(username);

        FeePayment p = new FeePayment();
        p.setCollection(c);
        p.setAmount(amount);
        p.setPaidAt(now);
        p.setCollectedBy(userId);
        p.setNote(note);
        paymentRepository.save(p);

        c.setAmountPaid(c.getAmountPaid().add(amount));
        c.setPaidAt(now);
        c.setCollectedBy(userId);
        c.setStatus(statusOf(c));
        collectionRepository.save(c);
    }

    private FeeCollection findCollection(Long id) {
        return collectionRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản thu của hộ"));
    }

    private FeeCollection newCollection(FeeItem fee, Household household, BigDecimal due) {
        FeeCollection c = new FeeCollection();
        c.setFeeItem(fee);
        c.setHousehold(household);
        c.setAmountDue(due);
        c.setAmountPaid(BigDecimal.ZERO);
        c.setStatus("UNPAID");
        return c;
    }

    private boolean isMandatory(FeeItem fee) {
        return "MANDATORY_AREA".equalsIgnoreCase(fee.getBillingType());
    }

    /** Phí bắt buộc = đơn giá x diện tích (làm tròn 2 chữ số thập phân). */
    private BigDecimal areaFee(Household household, FeeItem fee) {
        return household.getApartment().getAreaM2()
                .multiply(fee.getUnitPrice())
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal remaining(FeeCollection c) {
        return c.getAmountDue().subtract(c.getAmountPaid());
    }

    private String statusOf(FeeCollection c) {
        if (c.getAmountPaid().signum() <= 0) {
            return "UNPAID";
        }
        return c.getAmountPaid().compareTo(c.getAmountDue()) >= 0 ? "PAID" : "PARTIAL";
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private CollectionResponse toResponse(FeeCollection c, Map<Long, String> names) {
        FeeItem f = c.getFeeItem();
        Household h = c.getHousehold();
        return new CollectionResponse(
                c.getId(),
                f.getId(),
                f.getName(),
                f.getCategory(),
                f.getBillingType(),
                f.getBillingCycle(),
                f.getDueDate(),
                h.getId(),
                h.getApartment().getRoomCode(),
                h.getHeadOfHousehold(),
                c.getAmountDue(),
                c.getAmountPaid(),
                remaining(c),
                c.getStatus(),
                c.getPaidAt(),
                c.getCollectedBy(),
                c.getCollectedBy() == null ? null : names.get(c.getCollectedBy())
        );
    }

    private PaymentResponse toPaymentResponse(FeePayment p, Map<Long, String> names) {
        FeeCollection c = p.getCollection();
        FeeItem f = c.getFeeItem();
        Household h = c.getHousehold();
        return new PaymentResponse(
                p.getId(),
                c.getId(),
                f.getId(),
                f.getName(),
                h.getId(),
                h.getApartment().getRoomCode(),
                h.getHeadOfHousehold(),
                p.getAmount(),
                p.getPaidAt(),
                p.getCollectedBy(),
                p.getCollectedBy() == null ? null : names.get(p.getCollectedBy()),
                p.getNote()
        );
    }

    private NoticeLine toLine(FeeCollection c) {
        FeeItem f = c.getFeeItem();
        return new NoticeLine(
                c.getId(),
                f.getName(),
                f.getCategory(),
                f.getBillingCycle(),
                f.getDueDate(),
                c.getAmountDue(),
                c.getAmountPaid(),
                remaining(c),
                c.getStatus()
        );
    }
}
