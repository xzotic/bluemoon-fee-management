package com.bluemoon.resident.controller;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.service.ResidentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/residents")
public class ResidentController {

    private final ResidentService residentService;

    public ResidentController(ResidentService residentService) {
        this.residentService = residentService;
    }

    @GetMapping
    public ResponseEntity<List<ResidentResponse>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long householdId) {
        if (householdId != null) {
            return ResponseEntity.ok(residentService.listByHousehold(householdId));
        }
        if (keyword != null || status != null) {
            return ResponseEntity.ok(residentService.search(keyword, status));
        }
        return ResponseEntity.ok(residentService.listAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResidentResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(residentService.getById(id));
    }

    @PostMapping
    public ResponseEntity<ResidentResponse> create(@Valid @RequestBody ResidentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(residentService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ResidentResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody ResidentRequest request) {
        return ResponseEntity.ok(residentService.update(id, request));
    }

    /**
     * Ghi nhận biến động nhân khẩu (tạm trú / tạm vắng / chuyển đi ...)
     */
    @PatchMapping("/{id}/residency-status")
    public ResponseEntity<ResidentResponse> changeStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        String status = body.get("residencyStatus");
        String note = body.get("note");
        if (status == null || status.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(residentService.changeResidencyStatus(id, status, note));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        residentService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
