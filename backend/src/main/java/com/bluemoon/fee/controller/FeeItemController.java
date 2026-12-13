package com.bluemoon.fee.controller;

import com.bluemoon.fee.dto.FeeDtos.*;
import com.bluemoon.fee.service.FeeCollectionService;
import com.bluemoon.fee.service.FeeItemService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Khoản thu: phí dịch vụ, phí quản lý (theo m2) và các đợt đóng góp tự nguyện. */
@RestController
@RequestMapping("/api/v1/fee-items")
public class FeeItemController {

    private final FeeItemService feeItemService;
    private final FeeCollectionService collectionService;

    public FeeItemController(FeeItemService feeItemService, FeeCollectionService collectionService) {
        this.feeItemService = feeItemService;
        this.collectionService = collectionService;
    }

    @GetMapping
    public ResponseEntity<List<FeeItemResponse>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String billingType) {
        return ResponseEntity.ok(feeItemService.list(keyword, category, billingType));
    }

    @GetMapping("/{id}")
    public ResponseEntity<FeeItemResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(feeItemService.get(id));
    }

    @PostMapping
    public ResponseEntity<FeeItemResponse> create(
            @Valid @RequestBody FeeItemRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(feeItemService.create(request, authentication.getName()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<FeeItemResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody FeeItemRequest request) {
        return ResponseEntity.ok(feeItemService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        feeItemService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Tạo số tiền phải nộp cho mọi hộ (chỉ với phí bắt buộc). */
    @PostMapping("/{id}/generate-collections")
    public ResponseEntity<GenerateResult> generate(@PathVariable Long id) {
        return ResponseEntity.ok(collectionService.generate(id));
    }
}
