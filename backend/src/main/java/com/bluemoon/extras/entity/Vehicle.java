package com.bluemoon.extras.entity;

import com.bluemoon.resident.entity.Household;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Xe do hộ đăng ký. Phí gửi xe hằng tháng của hộ là tổng phí các xe. */
@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    /** MOTORBIKE hoặc CAR. */
    @Column(name = "vehicle_type", nullable = false, length = 20)
    private String vehicleType;

    /** Lưu dạng chữ hoa, đã bỏ khoảng trắng thừa; không trùng trong cả tòa nhà. */
    @Column(name = "license_plate", nullable = false, unique = true, length = 20)
    private String licensePlate;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public Household getHousehold() { return household; }
    public void setHousehold(Household household) { this.household = household; }
    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }
    public String getLicensePlate() { return licensePlate; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
