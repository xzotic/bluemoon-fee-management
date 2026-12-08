package com.bluemoon.resident.controller;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.service.HouseholdService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/households")
public class HouseholdController {

    private final HouseholdService householdService;

    public HouseholdController(HouseholdService householdService) {
        this.householdService = householdService;
    }

    @GetMapping
    public ResponseEntity<List<HouseholdResponse>> list(
            @RequestParam(required = false) String keyword) {
        if (keyword != null && !keyword.isBlank()) {
            return ResponseEntity.ok(householdService.search(keyword));
        }
        return ResponseEntity.ok(householdService.listAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<HouseholdResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(householdService.getById(id));
    }

    @PostMapping
    public ResponseEntity<HouseholdResponse> create(@Valid @RequestBody HouseholdRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(householdService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<HouseholdResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody HouseholdRequest request) {
        return ResponseEntity.ok(householdService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        householdService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
