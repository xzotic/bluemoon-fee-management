package com.bluemoon.extras.controller;

import com.bluemoon.extras.dto.ExtrasDtos.DeleteFeeResult;
import com.bluemoon.extras.dto.ExtrasDtos.MeterRow;
import com.bluemoon.extras.dto.ExtrasDtos.MeterSaveRequest;
import com.bluemoon.extras.dto.ExtrasDtos.TariffView;
import com.bluemoon.extras.dto.ExtrasDtos.UtilityRow;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveRequest;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveResult;
import com.bluemoon.extras.service.MeterReadingService;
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
    private final MeterReadingService meterReadingService;

    public UtilityController(UtilityBillService utilityBillService, MeterReadingService meterReadingService) {
        this.utilityBillService = utilityBillService;
        this.meterReadingService = meterReadingService;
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

    /** Deleting a month's bills is BQT_ADMIN only (DELETE under /api/v1/utilities/**). */
    @DeleteMapping("/bills")
    public ResponseEntity<DeleteFeeResult> delete(
            @RequestParam String utilityType,
            @RequestParam String billingCycle) {
        DeleteFeeResult result = utilityBillService.delete(utilityType, billingCycle);
        meterReadingService.clearIfMetered(utilityType, billingCycle);
        return ResponseEntity.ok(result);
    }

    /** The price list (tiers, VAT, environment fee) used to bill a metered utility. */
    @GetMapping("/tariffs")
    public ResponseEntity<TariffView> tariff(@RequestParam String utilityType) {
        return ResponseEntity.ok(meterReadingService.tariff(utilityType));
    }

    /** The meter-reading sheet of one month: every household with its old index filled in. */
    @GetMapping("/meter-readings")
    public ResponseEntity<List<MeterRow>> readings(
            @RequestParam String utilityType,
            @RequestParam String billingCycle) {
        return ResponseEntity.ok(meterReadingService.list(utilityType, billingCycle));
    }

    /** Saving readings creates the households' bills, so like every write it is BQT_ADMIN only. */
    @PutMapping("/meter-readings")
    public ResponseEntity<UtilitySaveResult> saveReadings(
            @Valid @RequestBody MeterSaveRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(meterReadingService.save(request, authentication.getName()));
    }
}
