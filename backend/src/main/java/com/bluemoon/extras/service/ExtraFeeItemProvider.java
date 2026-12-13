package com.bluemoon.extras.service;

import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import com.bluemoon.extras.dto.ExtrasDtos.DeleteFeeResult;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.fee.repository.FeeItemRepository;
import com.bluemoon.fee.repository.FeePaymentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Tìm hoặc tạo dòng fee_items ("Phí gửi xe tháng 11/2026", "Tiền điện tháng 11/2026", ...)
 * mà các khoản thu v2.0 gắn vào. Dùng nguyên repository và entity của module khoản thu,
 * nhờ vậy luồng thu tiền cũ chạy được trên các dòng này mà không phải sửa gì.
 */
@Component
public class ExtraFeeItemProvider {

    private final FeeItemRepository feeItemRepository;
    private final UserRepository userRepository;
    private final FeeCollectionRepository collectionRepository;
    private final FeePaymentRepository paymentRepository;

    public ExtraFeeItemProvider(
            FeeItemRepository feeItemRepository,
            UserRepository userRepository,
            FeeCollectionRepository collectionRepository,
            FeePaymentRepository paymentRepository) {
        this.feeItemRepository = feeItemRepository;
        this.userRepository = userRepository;
        this.collectionRepository = collectionRepository;
        this.paymentRepository = paymentRepository;
    }

    /** Khoản thu của loại và kỳ này, hoặc null nếu chưa tạo. */
    public FeeItem find(String category, String billingCycle) {
        return feeItemRepository.search(null, category, null).stream()
                .filter(f -> billingCycle.equals(f.getBillingCycle()))
                .findFirst()
                .orElse(null);
    }

    public FeeItem findOrCreate(String category, String billingType, String name, String description,
                                String billingCycle, LocalDate dueDate, String username) {
        FeeItem existing = find(category, billingCycle);
        if (existing != null) {
            if (dueDate != null) {
                existing.setDueDate(dueDate);
                return feeItemRepository.save(existing);
            }
            return existing;
        }
        FeeItem f = new FeeItem();
        f.setName(name);
        f.setCategory(category);
        f.setBillingType(billingType);
        f.setUnitPrice(BigDecimal.ZERO); // số tiền tùy từng hộ, không theo một đơn giá chung
        f.setBillingCycle(billingCycle);
        f.setDescription(description);
        f.setDueDate(dueDate);
        f.setCreatedBy(userRepository.findByUsername(username).map(User::getId).orElse(null));
        return feeItemRepository.save(f);
    }

    /**
     * Xóa khoản thu của loại và kỳ này cùng khoản của mọi hộ, chỉ khi chưa hộ nào nộp tiền.
     * Lịch sử nộp tiền phải giữ lại, nên chỉ cần một hộ đã nộp là không xóa gì cả.
     */
    @Transactional
    public DeleteFeeResult removeIfUnpaid(String category, String billingCycle) {
        FeeItem fee = find(category, billingCycle);
        if (fee == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chưa có khoản thu nào cho tháng này");
        }
        List<FeeCollection> collections = collectionRepository.search(fee.getId(), null, null, null);
        long paidHouseholds = collections.stream().filter(c -> c.getAmountPaid().signum() > 0).count();
        if (paidHouseholds > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể xóa: " + paidHouseholds + " hộ đã nộp tiền. Chưa có gì bị xóa.");
        }
        if (!paymentRepository.history(null, fee.getId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể xóa: khoản thu này đã có lịch sử thanh toán. Chưa có gì bị xóa.");
        }
        collectionRepository.deleteAll(collections);
        collectionRepository.flush(); // xóa khoản của các hộ trước, rồi mới xóa khoản thu
        feeItemRepository.delete(fee);
        return new DeleteFeeResult(fee.getId(), fee.getName(), collections.size());
    }
}
