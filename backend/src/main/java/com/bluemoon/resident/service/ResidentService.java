package com.bluemoon.resident.service;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.entity.ResidencyChange;
import com.bluemoon.resident.entity.Resident;
import com.bluemoon.resident.repository.HouseholdRepository;
import com.bluemoon.resident.repository.ResidencyChangeRepository;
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

    /** Các loại biến động có thể ghi vào lịch sử. */
    private static final Set<String> ALLOWED_CHANGE_TYPES = Set.of(
            "TAM_TRU", "TAM_VANG", "TRO_VE", "CHUYEN_DEN", "CHUYEN_DI", "KHAC"
    );

    private final ResidentRepository residentRepository;
    private final HouseholdRepository householdRepository;
    private final ResidencyChangeRepository changeRepository;

    public ResidentService(
            ResidentRepository residentRepository,
            HouseholdRepository householdRepository,
            ResidencyChangeRepository changeRepository) {
        this.residentRepository = residentRepository;
        this.householdRepository = householdRepository;
        this.changeRepository = changeRepository;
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
        return residentRepository.findByHouseholdIdWithDetails(householdId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ResidentResponse getById(Long id) {
        return toResponse(findWithDetails(id));
    }

    @Transactional
    public ResidentResponse create(ResidentRequest req) {
        validateStatus(req.residencyStatus());
        checkIdNumberUnique(req.idNumber(), null);
        Household household = householdRepository.findByIdWithApartment(req.householdId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hộ"));
        Resident r = new Resident();
        r.setHousehold(household);
        apply(r, req);
        return toResponse(residentRepository.save(r));
    }

    @Transactional
    public ResidentResponse update(Long id, ResidentRequest req) {
        validateStatus(req.residencyStatus());
        checkIdNumberUnique(req.idNumber(), id);
        Resident r = findWithDetails(id);
        if (!r.getHousehold().getId().equals(req.householdId())) {
            Household newHh = householdRepository.findByIdWithApartment(req.householdId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hộ"));
            r.setHousehold(newHh);
        }
        apply(r, req);
        return toResponse(residentRepository.save(r));
    }

    @Transactional
    public void delete(Long id) {
        Resident r = findWithDetails(id);
        residentRepository.delete(r); // lịch sử biến động tự xóa nhờ ON DELETE CASCADE
    }

    // ---------- Lịch sử biến động nhân khẩu ----------

    @Transactional(readOnly = true)
    public List<ResidencyChangeResponse> listChanges(Long residentId) {
        findWithDetails(residentId); // 404 nếu không có nhân khẩu này
        return changeRepository.findByResidentIdOrderByFromDateDescIdDesc(residentId).stream()
                .map(this::toChangeResponse)
                .toList();
    }

    /**
     * Ghi một biến động kèm ngày và cập nhật tình trạng cư trú hiện tại của nhân khẩu.
     */
    @Transactional
    public ResidencyChangeResponse recordChange(Long residentId, ResidencyChangeRequest req, String username) {
        Resident r = findWithDetails(residentId);

        String type = req.changeType() == null ? "" : req.changeType().trim().toUpperCase();
        if (!ALLOWED_CHANGE_TYPES.contains(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Loại biến động không hợp lệ. Cho phép: " + ALLOWED_CHANGE_TYPES);
        }
        if (req.toDate() != null && req.toDate().isBefore(req.fromDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày kết thúc không được trước ngày bắt đầu");
        }

        ResidencyChange c = new ResidencyChange();
        c.setResident(r);
        c.setChangeType(type);
        c.setFromDate(req.fromDate());
        c.setToDate(req.toDate());
        c.setReason(req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : null);
        c.setRecordedBy(username);

        String newStatus = statusAfter(type);
        if (newStatus != null) {
            r.setResidencyStatus(newStatus);
            residentRepository.save(r);
        }
        return toChangeResponse(changeRepository.save(c));
    }

    /** Tình trạng cư trú sau một biến động loại này (null = giữ nguyên). */
    private String statusAfter(String changeType) {
        return switch (changeType) {
            case "TAM_TRU" -> "TAM_TRU";
            case "TAM_VANG" -> "TAM_VANG";
            case "TRO_VE", "CHUYEN_DEN" -> "THUONG_TRU";
            case "CHUYEN_DI" -> "DA_CHUYEN_DI";
            default -> null;
        };
    }

    private Resident findWithDetails(Long id) {
        return residentRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân khẩu"));
    }

    private void validateStatus(String status) {
        if (status == null || !ALLOWED_STATUS.contains(status.trim().toUpperCase())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tình trạng cư trú không hợp lệ. Cho phép: " + ALLOWED_STATUS);
        }
    }

    private void checkIdNumberUnique(String idNumber, Long excludeId) {
        if (idNumber == null || idNumber.isBlank()) {
            return;
        }
        if (residentRepository.countByIdNumberExcluding(idNumber.trim(), excludeId) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Số giấy tờ này đã được dùng cho nhân khẩu khác");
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

    private ResidencyChangeResponse toChangeResponse(ResidencyChange c) {
        return new ResidencyChangeResponse(
                c.getId(),
                c.getResident().getId(),
                c.getChangeType(),
                c.getFromDate(),
                c.getToDate(),
                c.getReason(),
                c.getRecordedBy(),
                c.getCreatedAt()
        );
    }
}
