package com.bluemoon.extras.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bluemoon.extras.dto.ExtrasDtos.ParkingGenerateRequest;
import com.bluemoon.extras.dto.ExtrasDtos.ParkingGenerateResult;
import com.bluemoon.extras.dto.ExtrasDtos.ParkingPreview;
import com.bluemoon.extras.entity.Vehicle;
import com.bluemoon.extras.repository.VehicleRepository;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class ParkingFeeServiceTest {

    private final VehicleRepository vehicleRepo = mock(VehicleRepository.class);
    private final FeeCollectionRepository collectionRepo = mock(FeeCollectionRepository.class);
    private final ExtraFeeItemProvider feeItems = mock(ExtraFeeItemProvider.class);
    private final ParkingFeeService service = new ParkingFeeService(vehicleRepo, collectionRepo, feeItems);

    private Household household(long id, String room) {
        Apartment a = new Apartment();
        a.setRoomCode(room);
        a.setFloorNumber(5);
        a.setAreaM2(new BigDecimal("75.00"));
        Household h = new Household();
        h.setApartment(a);
        h.setHeadOfHousehold("Head of " + room);
        ReflectionTestUtils.setField(h, "id", id);
        return h;
    }

    private Vehicle vehicle(Household h, String type, String plate) {
        Vehicle v = new Vehicle();
        v.setHousehold(h);
        v.setVehicleType(type);
        v.setLicensePlate(plate);
        return v;
    }

    private FeeItem parkingFee() {
        FeeItem f = new FeeItem();
        f.setName("Phí gửi xe tháng 11/2026");
        ReflectionTestUtils.setField(f, "id", 9L);
        return f;
    }

    private FeeCollection collection(FeeItem fee, Household h, String due, String paid) {
        FeeCollection c = new FeeCollection();
        c.setFeeItem(fee);
        c.setHousehold(h);
        c.setAmountDue(new BigDecimal(due));
        c.setAmountPaid(new BigDecimal(paid));
        c.setStatus("UNPAID");
        return c;
    }

    private boolean same(String expected, BigDecimal actual) {
        return new BigDecimal(expected).compareTo(actual) == 0;
    }

    /** Ghi lại những gì service truyền vào saveAll. */
    private List<FeeCollection> captureSaves() {
        List<FeeCollection> saved = new ArrayList<>();
        when(collectionRepo.saveAll(any())).thenAnswer(inv -> {
            Iterable<FeeCollection> in = inv.getArgument(0);
            in.forEach(saved::add);
            return saved;
        });
        return saved;
    }

    private void givenFeeItem(FeeItem fee) {
        when(feeItems.findOrCreate(any(), any(), any(), any(), any(), any(), any())).thenReturn(fee);
    }

    @Test
    void preview_sumsVehiclesPerHousehold() {
        Household h1 = household(1L, "P0501");
        Household h2 = household(2L, "P0502");
        when(vehicleRepo.search(null, null, null)).thenReturn(List.of(
                vehicle(h1, "MOTORBIKE", "A"), vehicle(h1, "MOTORBIKE", "B"), vehicle(h1, "CAR", "C"),
                vehicle(h2, "MOTORBIKE", "D")));

        ParkingPreview p = service.preview();

        assertEquals(2, p.rows().size());
        assertEquals(2, p.rows().get(0).motorbikes());
        assertEquals(1, p.rows().get(0).cars());
        assertTrue(same("1340000", p.rows().get(0).amount()));
        assertTrue(same("70000", p.rows().get(1).amount()));
        assertTrue(same("1410000", p.total()));
    }

    @Test
    void generate_createsOneCollectionPerHouseholdWithVehicles() {
        Household h1 = household(1L, "P0501");
        Household h2 = household(2L, "P0502");
        when(vehicleRepo.search(null, null, null)).thenReturn(List.of(
                vehicle(h1, "MOTORBIKE", "A"), vehicle(h1, "MOTORBIKE", "B"), vehicle(h1, "CAR", "C"),
                vehicle(h2, "MOTORBIKE", "D")));
        givenFeeItem(parkingFee());
        when(collectionRepo.search(any(), any(), any(), any())).thenReturn(new ArrayList<>());
        List<FeeCollection> saved = captureSaves();

        ParkingGenerateResult r = service.generate(new ParkingGenerateRequest("2026-11", null), "admin");

        assertEquals(2, r.created());
        assertEquals(0, r.updated());
        assertEquals(2, saved.size());
        assertTrue(same("1340000", saved.get(0).getAmountDue()));
        assertTrue(same("70000", saved.get(1).getAmountDue()));
        assertEquals("UNPAID", saved.get(0).getStatus());
        assertTrue(same("1410000", r.totalAmount()));
    }

    @Test
    void generate_updatesUnpaidCollectionWhenVehiclesChanged() {
        Household h1 = household(1L, "P0501");
        FeeItem fee = parkingFee();
        when(vehicleRepo.search(null, null, null)).thenReturn(List.of(
                vehicle(h1, "MOTORBIKE", "A"), vehicle(h1, "CAR", "C")));
        givenFeeItem(fee);
        FeeCollection old = collection(fee, h1, "70000", "0");
        when(collectionRepo.search(any(), any(), any(), any())).thenReturn(new ArrayList<>(List.of(old)));
        captureSaves();

        ParkingGenerateResult r = service.generate(new ParkingGenerateRequest("2026-11", null), "admin");

        assertEquals(0, r.created());
        assertEquals(1, r.updated());
        assertTrue(same("1270000", old.getAmountDue()));
    }

    @Test
    void generate_neverChangesACollectionThatHasPayments() {
        Household h1 = household(1L, "P0501");
        FeeItem fee = parkingFee();
        when(vehicleRepo.search(null, null, null)).thenReturn(List.of(
                vehicle(h1, "MOTORBIKE", "A"), vehicle(h1, "CAR", "C")));
        givenFeeItem(fee);
        FeeCollection paid = collection(fee, h1, "70000", "70000");
        when(collectionRepo.search(any(), any(), any(), any())).thenReturn(new ArrayList<>(List.of(paid)));
        captureSaves();

        ParkingGenerateResult r = service.generate(new ParkingGenerateRequest("2026-11", null), "admin");

        assertEquals(1, r.skippedHasPayments());
        assertTrue(same("70000", paid.getAmountDue()));
    }

    @Test
    void generate_runningTwiceChangesNothing() {
        Household h1 = household(1L, "P0501");
        FeeItem fee = parkingFee();
        when(vehicleRepo.search(null, null, null)).thenReturn(List.of(vehicle(h1, "MOTORBIKE", "A")));
        givenFeeItem(fee);
        when(collectionRepo.search(any(), any(), any(), any()))
                .thenReturn(new ArrayList<>(List.of(collection(fee, h1, "70000", "0"))));
        List<FeeCollection> saved = captureSaves();

        ParkingGenerateResult r = service.generate(new ParkingGenerateRequest("2026-11", null), "admin");

        assertEquals(1, r.unchanged());
        assertTrue(saved.isEmpty());
    }

    @Test
    void generate_withoutVehiclesIs400AndCreatesNoFeeItem() {
        when(vehicleRepo.search(null, null, null)).thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.generate(new ParkingGenerateRequest("2026-11", null), "admin"));

        assertEquals(400, ex.getStatusCode().value());
        verify(feeItems, never()).findOrCreate(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void generate_badCycleIs400() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.generate(new ParkingGenerateRequest("2026-13", null), "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }
}
