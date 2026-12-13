package com.bluemoon.resident.service;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.ApartmentRepository;
import com.bluemoon.resident.repository.HouseholdRepository;
import com.bluemoon.resident.repository.ResidentRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class HouseholdService {

    private final HouseholdRepository householdRepository;
    private final ApartmentRepository apartmentRepository;
    private final ResidentRepository residentRepository;

    public HouseholdService(
            HouseholdRepository householdRepository,
            ApartmentRepository apartmentRepository,
            ResidentRepository residentRepository) {
        this.householdRepository = householdRepository;
        this.apartmentRepository = apartmentRepository;
        this.residentRepository = residentRepository;
    }

    @Transactional(readOnly = true)
    public List<HouseholdResponse> listAll() {
        return toResponses(householdRepository.search(null));
    }

    @Transactional(readOnly = true)
    public List<HouseholdResponse> search(String keyword) {
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        return toResponses(householdRepository.search(kw));
    }

    @Transactional(readOnly = true)
    public HouseholdResponse getById(Long id) {
        Household h = findWithApartment(id);
        return toResponse(h, residentRepository.countByHouseholdId(id));
    }

    @Transactional
    public HouseholdResponse create(HouseholdRequest req) {
        Apartment apartment = apartmentRepository.findById(req.apartmentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy căn hộ"));
        if (householdRepository.existsByApartmentId(req.apartmentId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Căn hộ này đã có hộ ở");
        }
        Household h = new Household();
        h.setApartment(apartment);
        apply(h, req);
        Household saved = householdRepository.save(h);
        return toResponse(saved, 0);
    }

    @Transactional
    public HouseholdResponse update(Long id, HouseholdRequest req) {
        Household h = findWithApartment(id);
        if (!h.getApartment().getId().equals(req.apartmentId())) {
            Apartment newApt = apartmentRepository.findById(req.apartmentId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy căn hộ"));
            if (householdRepository.existsByApartmentId(req.apartmentId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Căn hộ chuyển đến đã có hộ ở");
            }
            h.setApartment(newApt);
        }
        apply(h, req);
        Household saved = householdRepository.save(h);
        return toResponse(saved, residentRepository.countByHouseholdId(id));
    }

    @Transactional
    public void delete(Long id) {
        Household h = findWithApartment(id);
        if (residentRepository.existsByHouseholdId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể xóa hộ còn nhân khẩu. Hãy xóa các nhân khẩu trước.");
        }
        try {
            householdRepository.delete(h);
            householdRepository.flush(); // ép kiểm tra khóa ngoại ngay để báo lỗi rõ ràng
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể xóa hộ vì đã có khoản thu hoặc lịch sử nộp tiền.");
        }
    }

    private Household findWithApartment(Long id) {
        return householdRepository.findByIdWithApartment(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hộ"));
    }

    private void apply(Household h, HouseholdRequest req) {
        h.setHeadOfHousehold(req.headOfHousehold().trim());
        h.setPhone(req.phone() != null && !req.phone().isBlank() ? req.phone().trim() : null);
        h.setMoveInDate(req.moveInDate());
    }

    /** Đếm nhân khẩu cho mọi hộ bằng một truy vấn thay vì mỗi hộ một truy vấn. */
    private List<HouseholdResponse> toResponses(List<Household> households) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : residentRepository.countMembersPerHousehold()) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return households.stream()
                .map(h -> toResponse(h, counts.getOrDefault(h.getId(), 0L)))
                .toList();
    }

    private HouseholdResponse toResponse(Household h, long members) {
        var apt = h.getApartment();
        return new HouseholdResponse(
                h.getId(),
                apt.getId(),
                apt.getRoomCode(),
                apt.getFloorNumber(),
                apt.getAreaM2(),
                h.getHeadOfHousehold(),
                h.getPhone(),
                h.getMoveInDate(),
                (int) members
        );
    }
}
