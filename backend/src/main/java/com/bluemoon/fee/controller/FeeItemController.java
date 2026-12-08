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

/**
 * Fee items. Creating, changing, deleting and generating collections are BQT_ADMIN only
 * (the rule is in SecurityConfig for POST/PUT/PATCH/DELETE on /api/v1/fee-items/**).
 */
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

    /** Create the amount due for every household (mandatory fees only). */
    @PostMapping("/{id}/generate-collections")
    public ResponseEntity<GenerateResult> generate(@PathVariable Long id) {
        return ResponseEntity.ok(collectionService.generate(id));
    }
}
