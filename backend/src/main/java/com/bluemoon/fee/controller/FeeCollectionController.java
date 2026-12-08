package com.bluemoon.fee.controller;

import com.bluemoon.fee.dto.FeeDtos.*;
import com.bluemoon.fee.service.FeeCollectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** What each household owes and has paid. Deleting a collection is BQT_ADMIN only (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/fee-collections")
public class FeeCollectionController {

    private final FeeCollectionService collectionService;

    public FeeCollectionController(FeeCollectionService collectionService) {
        this.collectionService = collectionService;
    }

    @GetMapping
    public ResponseEntity<List<CollectionResponse>> list(
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) Long householdId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(collectionService.list(feeItemId, householdId, status, keyword));
    }

    /** Every individual payment, newest first. */
    @GetMapping("/history")
    public ResponseEntity<List<PaymentResponse>> history(
            @RequestParam(required = false) Long householdId,
            @RequestParam(required = false) Long feeItemId) {
        return ResponseEntity.ok(collectionService.history(householdId, feeItemId));
    }

    /** Payment notice of a household: one billing cycle, or everything outstanding if no cycle is given. */
    @GetMapping("/notice")
    public ResponseEntity<HouseholdNotice> notice(
            @RequestParam Long householdId,
            @RequestParam(required = false) String billingCycle) {
        return ResponseEntity.ok(collectionService.notice(householdId, billingCycle));
    }

    @GetMapping("/{id}/payments")
    public ResponseEntity<List<PaymentResponse>> payments(@PathVariable Long id) {
        return ResponseEntity.ok(collectionService.paymentsOf(id));
    }

    @PostMapping
    public ResponseEntity<CollectionResponse> create(
            @Valid @RequestBody CollectionCreateRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(collectionService.create(request, authentication.getName()));
    }

    @PostMapping("/{id}/pay")
    public ResponseEntity<CollectionResponse> pay(
            @PathVariable Long id,
            @Valid @RequestBody PaymentRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(collectionService.pay(id, request, authentication.getName()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        collectionService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
