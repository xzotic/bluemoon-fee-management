package com.bluemoon.resident.service;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.entity.Resident;
import com.bluemoon.resident.repository.HouseholdRepository;
import com.bluemoon.resident.repository.ResidentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@Service
public class ResidentService {

    private static final Set<String> ALLOWED_STATUS = Set.of(
            "THUONG_TRU", "TAM_TRU", "TAM_VANG", "DA_CHUYEN_DI", "KHAC"
    );

    private final ResidentRepository residentRepository;
    private final HouseholdRepository householdRepository;

    public ResidentService(ResidentRepository residentRepository, HouseholdRepository householdRepository) {
        this.residentRepository = residentRepository;
        this.householdRepository = householdRepository;
    }

    @Transactional(readOnly = true)
    public List<ResidentResponse> listAll() {
        return residentRepository.search(null, null).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ResidentResponse> search(String keyword, String status) {
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        String st = (status == null || status.isBlank()) ? null : status.trim().toUpperCase();
        return residentRepository.search(kw, st).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ResidentResponse> listByHousehold(Long householdId) {
        return residentRepository.findByHouseholdId(householdId).stream()
                .map(r -> residentRepository.findByIdWithDetails(r.getId())
                        .map(this::toResponse)
                        .orElse(null))
                .filter(r -> r != null)
                .toList();
    }

    @Transactional(readOnly = true)
    public ResidentResponse getById(Long id) {
        return toResponse(findWithDetails(id));
    }

    @Transactional
    public ResidentResponse create(ResidentRequest req) {
        validateStatus(req.residencyStatus());
        Household household = householdRepository.findByIdWithApartment(req.householdId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found"));
        Resident r = new Resident();
        r.setHousehold(household);
        apply(r, req);
        return toResponse(residentRepository.save(r));
    }

    @Transactional
    public ResidentResponse update(Long id, ResidentRequest req) {
        validateStatus(req.residencyStatus());
        Resident r = findWithDetails(id);
        if (!r.getHousehold().getId().equals(req.householdId())) {
            Household newHh = householdRepository.findByIdWithApartment(req.householdId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found"));
            r.setHousehold(newHh);
        }
        apply(r, req);
        return toResponse(residentRepository.save(r));
    }

    /**
     * Record a residency change (biến động nhân khẩu): update status + note.
     */
    @Transactional
    public ResidentResponse changeResidencyStatus(Long id, String newStatus, String note) {
        validateStatus(newStatus);
        Resident r = findWithDetails(id);
        String oldStatus = r.getResidencyStatus();
        r.setResidencyStatus(newStatus.trim().toUpperCase());
        String changeNote = (note != null && !note.isBlank()) ? note.trim() : null;
        if (changeNote != null) {
            String existing = r.getNote() == null ? "" : r.getNote() + " | ";
            r.setNote(existing + "Đổi từ " + oldStatus + " → " + newStatus + ": " + changeNote);
        }
        return toResponse(residentRepository.save(r));
    }

    @Transactional
    public void delete(Long id) {
        Resident r = findWithDetails(id);
        residentRepository.delete(r);
    }

    private Resident findWithDetails(Long id) {
        return residentRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resident not found"));
    }

    private void validateStatus(String status) {
        if (status == null || !ALLOWED_STATUS.contains(status.trim().toUpperCase())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid residency status. Allowed: " + ALLOWED_STATUS);
        }
    }

    private void apply(Resident r, ResidentRequest req) {
        r.setFullName(req.fullName().trim());
        r.setIdNumber(req.idNumber() != null && !req.idNumber().isBlank() ? req.idNumber().trim() : null);
        r.setDateOfBirth(req.dateOfBirth());
        r.setResidencyStatus(req.residencyStatus().trim().toUpperCase());
        r.setNote(req.note() != null && !req.note().isBlank() ? req.note().trim() : null);
    }

    private ResidentResponse toResponse(Resident r) {
        var h = r.getHousehold();
        var a = h.getApartment();
        return new ResidentResponse(
                r.getId(),
                h.getId(),
                a.getRoomCode(),
                h.getHeadOfHousehold(),
                r.getFullName(),
                r.getIdNumber(),
                r.getDateOfBirth(),
                r.getResidencyStatus(),
                r.getNote()
        );
    }
}
