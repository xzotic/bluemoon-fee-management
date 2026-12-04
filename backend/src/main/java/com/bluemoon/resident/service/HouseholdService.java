package com.bluemoon.resident.service;

import com.bluemoon.resident.dto.ResidentDtos.*;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.ApartmentRepository;
import com.bluemoon.resident.repository.HouseholdRepository;
import com.bluemoon.resident.repository.ResidentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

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
        return householdRepository.search(null).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<HouseholdResponse> search(String keyword) {
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        return householdRepository.search(kw).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public HouseholdResponse getById(Long id) {
        return toResponse(findWithApartment(id));
    }

    @Transactional
    public HouseholdResponse create(HouseholdRequest req) {
        Apartment apartment = apartmentRepository.findById(req.apartmentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Apartment not found"));
        if (householdRepository.existsByApartmentId(req.apartmentId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This apartment already has a household");
        }
        Household h = new Household();
        h.setApartment(apartment);
        apply(h, req);
        return toResponse(householdRepository.save(h));
    }

    @Transactional
    public HouseholdResponse update(Long id, HouseholdRequest req) {
        Household h = findWithApartment(id);
        if (!h.getApartment().getId().equals(req.apartmentId())) {
            Apartment newApt = apartmentRepository.findById(req.apartmentId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Apartment not found"));
            if (householdRepository.existsByApartmentId(req.apartmentId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Target apartment already has a household");
            }
            h.setApartment(newApt);
        }
        apply(h, req);
        return toResponse(householdRepository.save(h));
    }

    @Transactional
    public void delete(Long id) {
        Household h = findWithApartment(id);
        if (!residentRepository.findByHouseholdId(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete household that still has residents. Remove residents first.");
        }
        householdRepository.delete(h);
    }

    private Household findWithApartment(Long id) {
        return householdRepository.findByIdWithApartment(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found"));
    }

    private void apply(Household h, HouseholdRequest req) {
        h.setHeadOfHousehold(req.headOfHousehold().trim());
        h.setPhone(req.phone() != null && !req.phone().isBlank() ? req.phone().trim() : null);
        h.setMoveInDate(req.moveInDate());
    }

    private HouseholdResponse toResponse(Household h) {
        var apt = h.getApartment();
        int members = residentRepository.findByHouseholdId(h.getId()).size();
        return new HouseholdResponse(
                h.getId(),
                apt.getId(),
                apt.getRoomCode(),
                apt.getFloorNumber(),
                apt.getAreaM2(),
                h.getHeadOfHousehold(),
                h.getPhone(),
                h.getMoveInDate(),
                members
        );
    }
}
