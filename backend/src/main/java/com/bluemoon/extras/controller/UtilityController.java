package com.bluemoon.extras.controller;

import com.bluemoon.extras.dto.ExtrasDtos.UtilityRow;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveRequest;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveResult;
import com.bluemoon.extras.service.UtilityBillService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Electricity / water / internet collected on behalf of providers. Saving is BQT_ADMIN only (PUT under /api/v1/utilities/**). */
@RestController
@RequestMapping("/api/v1/utilities")
public class UtilityController {

    private final UtilityBillService utilityBillService;

    public UtilityController(UtilityBillService utilityBillService) {
        this.utilityBillService = utilityBillService;
    }

    @GetMapping("/bills")
    public ResponseEntity<List<UtilityRow>> list(
            @RequestParam String utilityType,
            @RequestParam String billingCycle) {
        return ResponseEntity.ok(utilityBillService.list(utilityType, billingCycle));
    }

    @PutMapping("/bills")
    public ResponseEntity<UtilitySaveResult> save(
            @Valid @RequestBody UtilitySaveRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(utilityBillService.save(request, authentication.getName()));
    }
}
