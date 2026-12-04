package com.bluemoon.fee.controller;

import com.bluemoon.fee.dto.FeeItemRequest;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.service.FeeItemService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/fee-items")
@CrossOrigin(origins = "*")
public class FeeItemController {

    private final FeeItemService feeItemService;

    public FeeItemController(FeeItemService feeItemService) {
        this.feeItemService = feeItemService;
    }

    @GetMapping
    public List<FeeItem> getAllFeeItems(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String billingType) {
        return feeItemService.getAllFeeItems(category, billingType);
    }

    @GetMapping("/{id}")
    public FeeItem getFeeItemById(@PathVariable Long id) {
        return feeItemService.getFeeItemById(id);
    }

    @PostMapping
    public ResponseEntity<FeeItem> createFeeItem(@RequestBody FeeItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(feeItemService.createFeeItem(request));
    }

    @PutMapping("/{id}")
    public FeeItem updateFeeItem(@PathVariable Long id, @RequestBody FeeItemRequest request) {
        return feeItemService.updateFeeItem(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFeeItem(@PathVariable Long id) {
        feeItemService.deleteFeeItem(id);
        return ResponseEntity.noContent().build();
    }
}