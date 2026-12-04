package com.bluemoon.fee.controller;

import com.bluemoon.fee.dto.FeeCollectionRequest;
import com.bluemoon.fee.dto.PaymentRequest;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.service.FeeCollectionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/fee-collections")
@CrossOrigin(origins = "*")
public class FeeCollectionController {

    private final FeeCollectionService feeCollectionService;

    public FeeCollectionController(FeeCollectionService feeCollectionService) {
        this.feeCollectionService = feeCollectionService;
    }

    @GetMapping
    public List<FeeCollection> getCollections(
            @RequestParam(required = false) Long householdId,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) String status) {
        return feeCollectionService.getCollections(householdId, feeItemId, status);
    }

    @GetMapping("/history")
    public List<FeeCollection> getPaymentHistory() {
        return feeCollectionService.getPaymentHistory();
    }

    @PostMapping
    public ResponseEntity<FeeCollection> createCollection(@RequestBody FeeCollectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(feeCollectionService.createCollection(request));
    }

    @PostMapping("/{id}/pay")
    public FeeCollection payCollection(
            @PathVariable Long id,
            @RequestBody PaymentRequest request) {
        return feeCollectionService.recordPayment(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCollection(@PathVariable Long id) {
        feeCollectionService.deleteCollection(id);
        return ResponseEntity.noContent().build();
    }
}