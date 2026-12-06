package com.bluemoon.extras.service;

import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeItemRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Finds or creates the fee_items row ("Phí gửi xe tháng 11/2026", "Tiền điện tháng 11/2026", ...)
 * that the v2.0 collections hang on. Uses the fee module's repository and entity as they are,
 * so the fee module's payment flow works on these rows without any change.
 */
@Component
public class ExtraFeeItemProvider {

    private final FeeItemRepository feeItemRepository;
    private final UserRepository userRepository;

    public ExtraFeeItemProvider(FeeItemRepository feeItemRepository, UserRepository userRepository) {
        this.feeItemRepository = feeItemRepository;
        this.userRepository = userRepository;
    }

    /** The fee item of this category and cycle, or null if none was created yet. */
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
        f.setUnitPrice(BigDecimal.ZERO); // the amount depends on the household, not on one unit price
        f.setBillingCycle(billingCycle);
        f.setDescription(description);
        f.setDueDate(dueDate);
        f.setCreatedBy(userRepository.findByUsername(username).map(User::getId).orElse(null));
        return feeItemRepository.save(f);
    }
}
