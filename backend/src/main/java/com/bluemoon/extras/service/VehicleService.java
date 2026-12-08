package com.bluemoon.extras.service;

import com.bluemoon.extras.dto.ExtrasDtos.VehicleRequest;
import com.bluemoon.extras.dto.ExtrasDtos.VehicleResponse;
import com.bluemoon.extras.entity.Vehicle;
import com.bluemoon.extras.repository.VehicleRepository;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.HouseholdRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final HouseholdRepository householdRepository;

    public VehicleService(VehicleRepository vehicleRepository, HouseholdRepository householdRepository) {
        this.vehicleRepository = vehicleRepository;
        this.householdRepository = householdRepository;
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> list(Long householdId, String vehicleType, String keyword) {
        String type = blankToNull(vehicleType) == null ? null : vehicleType.trim().toUpperCase(Locale.ROOT);
        return vehicleRepository.search(householdId, type, blankToNull(keyword)).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public VehicleResponse create(VehicleRequest req) {
        String type = ExtraFeeRules.vehicleType(req.vehicleType());
        String plate = ExtraFeeRules.licensePlate(req.licensePlate());
        if (vehicleRepository.existsByLicensePlate(plate)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "License plate is already registered");
        }
        Vehicle v = new Vehicle();
        v.setHousehold(findHousehold(req.householdId()));
        v.setVehicleType(type);
        v.setLicensePlate(plate);
        return toResponse(vehicleRepository.save(v));
    }

    @Transactional
    public VehicleResponse update(Long id, VehicleRequest req) {
        Vehicle v = find(id);
        String type = ExtraFeeRules.vehicleType(req.vehicleType());
        String plate = ExtraFeeRules.licensePlate(req.licensePlate());
        if (vehicleRepository.existsByLicensePlateAndIdNot(plate, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "License plate is already registered");
        }
        v.setHousehold(findHousehold(req.householdId()));
        v.setVehicleType(type);
        v.setLicensePlate(plate);
        return toResponse(vehicleRepository.save(v));
    }

    /** Fees already generated for past months are not touched; only the next generation sees the change. */
    @Transactional
    public void delete(Long id) {
        vehicleRepository.delete(find(id));
    }

    private Vehicle find(Long id) {
        return vehicleRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found"));
    }

    private Household findHousehold(Long id) {
        return householdRepository.findByIdWithApartment(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found"));
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private VehicleResponse toResponse(Vehicle v) {
        Household h = v.getHousehold();
        return new VehicleResponse(
                v.getId(),
                h.getId(),
                h.getApartment().getRoomCode(),
                h.getHeadOfHousehold(),
                v.getVehicleType(),
                v.getLicensePlate(),
                ExtraFeeRules.monthlyFee(v.getVehicleType()),
                v.getCreatedAt());
    }
}
