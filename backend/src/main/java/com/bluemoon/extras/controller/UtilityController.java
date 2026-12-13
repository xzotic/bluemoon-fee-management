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

/** Điện / nước / internet thu hộ nhà cung cấp. */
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

    /** Xóa hóa đơn (và chỉ số công tơ) của một tháng; không cho xóa nếu đã có hộ nộp. */
    @DeleteMapping("/bills")
    public ResponseEntity<DeleteFeeResult> delete(
            @RequestParam String utilityType,
            @RequestParam String billingCycle) {
        return ResponseEntity.ok(meterReadingService.deleteBills(utilityType, billingCycle));
    }

    /** Bảng giá (bậc thang, VAT, phí môi trường) dùng để tính tiền điện/nước. */
    @GetMapping("/tariffs")
    public ResponseEntity<TariffView> tariff(@RequestParam String utilityType) {
        return ResponseEntity.ok(meterReadingService.tariff(utilityType));
    }

    /** Sửa bảng giá, ví dụ khi nhà cung cấp đổi giá hoặc thuế suất thay đổi. */
    @PutMapping("/tariffs")
    public ResponseEntity<TariffView> updateTariff(@Valid @RequestBody TariffUpdateRequest request) {
        return ResponseEntity.ok(meterReadingService.updateTariff(request));
    }

    /** Bảng chốt chỉ số của một tháng: mọi hộ, đã điền sẵn chỉ số cũ. */
    @GetMapping("/meter-readings")
    public ResponseEntity<List<MeterRow>> readings(
            @RequestParam String utilityType,
            @RequestParam String billingCycle) {
        return ResponseEntity.ok(meterReadingService.list(utilityType, billingCycle));
    }

    /** Lưu chỉ số đồng thời tạo hóa đơn cho các hộ. */
    @PutMapping("/meter-readings")
    public ResponseEntity<UtilitySaveResult> saveReadings(
            @Valid @RequestBody MeterSaveRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(meterReadingService.save(request, authentication.getName()));
    }
}
