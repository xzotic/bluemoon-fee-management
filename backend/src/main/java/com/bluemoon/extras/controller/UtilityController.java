package com.bluemoon.extras.controller;

import com.bluemoon.extras.dto.ExtrasDtos.DeleteFeeResult;
import com.bluemoon.extras.dto.ExtrasDtos.MeterRow;
import com.bluemoon.extras.dto.ExtrasDtos.MeterSaveRequest;
import com.bluemoon.extras.dto.ExtrasDtos.TariffUpdateRequest;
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

/** Electricity / water / internet collected on behalf of providers. */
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

    /** Deletes a month's bills (and readings), refused once anyone has paid. */
    @DeleteMapping("/bills")
    public ResponseEntity<DeleteFeeResult> delete(
            @RequestParam String utilityType,
            @RequestParam String billingCycle) {
        return ResponseEntity.ok(meterReadingService.deleteBills(utilityType, billingCycle));
    }

    /** The price list (tiers, VAT, environment fee) used to bill a metered utility. */
    @GetMapping("/tariffs")
    public ResponseEntity<TariffView> tariff(@RequestParam String utilityType) {
        return ResponseEntity.ok(meterReadingService.tariff(utilityType));
    }

    /** Change the price list (tiers, VAT, environment fee), e.g. when the provider or the tax rate changes. */
    @PutMapping("/tariffs")
    public ResponseEntity<TariffView> updateTariff(@Valid @RequestBody TariffUpdateRequest request) {
        return ResponseEntity.ok(meterReadingService.updateTariff(request));
    }

    /** The meter-reading sheet of one month: every household with its old index filled in. */
    @GetMapping("/meter-readings")
    public ResponseEntity<List<MeterRow>> readings(
            @RequestParam String utilityType,
            @RequestParam String billingCycle) {
        return ResponseEntity.ok(meterReadingService.list(utilityType, billingCycle));
    }

    /** Saving readings creates the households' bills. */
    @PutMapping("/meter-readings")
    public ResponseEntity<UtilitySaveResult> saveReadings(
            @Valid @RequestBody MeterSaveRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(meterReadingService.save(request, authentication.getName()));
    }
}
