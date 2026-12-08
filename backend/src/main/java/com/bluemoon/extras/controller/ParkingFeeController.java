package com.bluemoon.extras.controller;

import com.bluemoon.extras.dto.ExtrasDtos.DeleteFeeResult;
import com.bluemoon.extras.dto.ExtrasDtos.ParkingGenerateRequest;
import com.bluemoon.extras.dto.ExtrasDtos.ParkingGenerateResult;
import com.bluemoon.extras.dto.ExtrasDtos.ParkingPreview;
import com.bluemoon.extras.service.ParkingFeeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Parking fee of the month. Generating is a POST under /api/v1/vehicles/**, so it is BQT_ADMIN only. */
@RestController
@RequestMapping("/api/v1/vehicles/parking-fees")
public class ParkingFeeController {

    private final ParkingFeeService parkingFeeService;

    public ParkingFeeController(ParkingFeeService parkingFeeService) {
        this.parkingFeeService = parkingFeeService;
    }

    @GetMapping("/preview")
    public ResponseEntity<ParkingPreview> preview() {
        return ResponseEntity.ok(parkingFeeService.preview());
    }

    @PostMapping("/generate")
    public ResponseEntity<ParkingGenerateResult> generate(
            @Valid @RequestBody ParkingGenerateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(parkingFeeService.generate(request, authentication.getName()));
    }

    /** Deleting a month's parking fee is a DELETE under /api/v1/vehicles/**, so it is BQT_ADMIN only. */
    @DeleteMapping
    public ResponseEntity<DeleteFeeResult> delete(@RequestParam String billingCycle) {
        return ResponseEntity.ok(parkingFeeService.delete(billingCycle));
    }
}
