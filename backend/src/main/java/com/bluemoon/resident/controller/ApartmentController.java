package com.bluemoon.resident.controller;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.service.ApartmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/apartments")
public class ApartmentController {

    private final ApartmentService apartmentService;

    public ApartmentController(ApartmentService apartmentService) {
        this.apartmentService = apartmentService;
    }

    @GetMapping
    public ResponseEntity<List<ApartmentResponse>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String roomCode,
            @RequestParam(required = false) Integer floor,
            @RequestParam(required = false) String type) {
        // keyword matches room code or owner name; roomCode is kept as an alias for older callers
        String kw = keyword != null ? keyword : roomCode;
        if (kw != null || floor != null || type != null) {
            return ResponseEntity.ok(apartmentService.search(kw, floor, type));
        }
        return ResponseEntity.ok(apartmentService.listAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApartmentResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(apartmentService.getById(id));
    }

    @PostMapping
    public ResponseEntity<ApartmentResponse> create(@Valid @RequestBody ApartmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(apartmentService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApartmentResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody ApartmentRequest request) {
        return ResponseEntity.ok(apartmentService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        apartmentService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
