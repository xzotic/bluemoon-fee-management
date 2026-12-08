package com.bluemoon.resident.service;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.repository.ApartmentRepository;
import com.bluemoon.resident.repository.HouseholdRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@Service
public class ApartmentService {

    private static final Set<String> ALLOWED_TYPES = Set.of("RESIDENTIAL", "KIOT", "PENTHOUSE");

    private final ApartmentRepository apartmentRepository;
    private final HouseholdRepository householdRepository;

    public ApartmentService(ApartmentRepository apartmentRepository, HouseholdRepository householdRepository) {
        this.apartmentRepository = apartmentRepository;
        this.householdRepository = householdRepository;
    }

    @Transactional(readOnly = true)
    public List<ApartmentResponse> listAll() {
        return apartmentRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ApartmentResponse> search(String keyword, Integer floor, String type) {
        String code = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        String t = (type == null || type.isBlank()) ? null : type.trim().toUpperCase();
        return apartmentRepository.search(code, floor, t).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ApartmentResponse getById(Long id) {
        return toResponse(findEntity(id));
    }

    @Transactional
    public ApartmentResponse create(ApartmentRequest req) {
        if (apartmentRepository.existsByRoomCode(req.roomCode().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Room code already exists");
        }
        Apartment a = new Apartment();
        apply(a, req);
        return toResponse(apartmentRepository.save(a));
    }

    @Transactional
    public ApartmentResponse update(Long id, ApartmentRequest req) {
        Apartment a = findEntity(id);
        String newCode = req.roomCode().trim();
        if (!a.getRoomCode().equalsIgnoreCase(newCode) && apartmentRepository.existsByRoomCode(newCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Room code already exists");
        }
        apply(a, req);
        return toResponse(apartmentRepository.save(a));
    }

    @Transactional
    public void delete(Long id) {
        Apartment a = findEntity(id);
        if (householdRepository.existsByApartmentId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete apartment that still has a household. Remove the household first.");
        }
        apartmentRepository.delete(a);
    }

    private Apartment findEntity(Long id) {
        return apartmentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Apartment not found"));
    }

    private String normalizeType(String type) {
        String t = type == null ? "" : type.trim().toUpperCase();
        if (!ALLOWED_TYPES.contains(t)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid apartment type. Allowed: " + ALLOWED_TYPES);
        }
        return t;
    }

    private void apply(Apartment a, ApartmentRequest req) {
        a.setRoomCode(req.roomCode().trim());
        a.setFloorNumber(req.floorNumber());
        a.setAreaM2(req.areaM2());
        a.setApartmentType(normalizeType(req.apartmentType()));
        a.setOwnerName(req.ownerName() != null && !req.ownerName().isBlank() ? req.ownerName().trim() : null);
    }

    private ApartmentResponse toResponse(Apartment a) {
        return new ApartmentResponse(
                a.getId(),
                a.getRoomCode(),
                a.getFloorNumber(),
                a.getAreaM2(),
                a.getApartmentType(),
                a.getOwnerName()
        );
    }
}
