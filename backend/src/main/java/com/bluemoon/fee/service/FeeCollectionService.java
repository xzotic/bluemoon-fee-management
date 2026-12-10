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

    // ---------- Queries ----------

    @Transactional(readOnly = true)
    public List<CollectionResponse> list(Long feeItemId, Long householdId, String status, String keyword) {
        String st = blankToNull(status) == null ? null : status.trim().toUpperCase();
        List<FeeCollection> rows = collectionRepository.search(feeItemId, householdId, st, blankToNull(keyword));
        Map<Long, String> names = userDirectory.namesOf(rows.stream().map(FeeCollection::getCollectedBy).toList());
        return rows.stream().map(c -> toResponse(c, names)).toList();
    }

    /** Every individual payment, newest first. */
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
     * Payment notice (thông báo thu phí) of one household.
     * With a billing cycle: every fee of that cycle. Without: everything still outstanding.
     */
    @Transactional(readOnly = true)
    public HouseholdNotice notice(Long householdId, String billingCycle) {
        Household h = householdRepository.findByIdWithApartment(householdId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found"));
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

    // ---------- Commands ----------

    /** Assign one fee to one household (and optionally take the payment at once). */
    @Transactional
    public CollectionResponse create(CollectionCreateRequest req, String username) {
        FeeItem fee = feeItemRepository.findById(req.feeItemId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fee item not found"));
        Household household = householdRepository.findByIdWithApartment(req.householdId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found"));
        if (!FeeItemService.CATEGORIES.contains(fee.getCategory())) {
            // Parking, electricity, water and internet amounts come from vehicles and bills (v2.0 screens),
            // never from an amount typed here.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This fee is billed from the Services screens (vehicles, utilities), not assigned by hand");
        }
        if (collectionRepository.existsByFeeItemIdAndHouseholdId(req.feeItemId(), req.householdId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This household already has this fee");
        }

        BigDecimal due;
        if (isMandatory(fee)) {
            due = areaFee(household, fee);
        } else {
            due = req.amountDue() != null ? req.amountDue() : fee.getUnitPrice();
            if (due == null || due.signum() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the contribution amount");
            }
        }

        FeeCollection saved = collectionRepository.save(newCollection(fee, household, due));
        if (Boolean.TRUE.equals(req.payNow())) {
            applyPayment(saved, due, null, username);
        }
        return toResponse(saved, userDirectory.namesOf(Collections.singletonList(saved.getCollectedBy())));
    }

    /** Create the amount due for every household for a mandatory fee. Households that already have it are skipped. */
    @Transactional
    public GenerateResult generate(Long feeItemId) {
        FeeItem fee = feeItemRepository.findById(feeItemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fee item not found"));
        if (!isMandatory(fee)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only mandatory (per m2) fees can be generated for all households. "
                            + "Voluntary contributions are recorded per household.");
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

    /** Record a payment (full or partial). Every payment is kept as its own history row. */
    @Transactional
    public CollectionResponse pay(Long collectionId, PaymentRequest req, String username) {
        FeeCollection c = collectionRepository.findByIdForUpdate(collectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Collection not found"));
        applyPayment(c, req.amount(), blankToNull(req.note()), username);
        return toResponse(c, userDirectory.namesOf(Collections.singletonList(c.getCollectedBy())));
    }

    /** Only collections without any payment can be removed (payments are an audit trail). */
    @Transactional
    public void delete(Long id) {
        FeeCollection c = findCollection(id);
        if (c.getAmountPaid().signum() > 0 || paymentRepository.existsByCollectionId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete a collection that already has payments");
        }
        collectionRepository.delete(c);
    }

    // ---------- Helpers ----------

    private void applyPayment(FeeCollection c, BigDecimal amount, String note, String username) {
        if (amount == null || amount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment amount must be greater than zero");
        }
        BigDecimal remaining = remaining(c);
        if (amount.compareTo(remaining) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Payment exceeds the remaining balance of " + remaining.toPlainString());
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
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Collection not found"));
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

    /** Mandatory fee = unit price x apartment area (rounded to 2 decimals). */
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
