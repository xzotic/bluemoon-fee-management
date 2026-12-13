package com.bluemoon.resident.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "residents")
public class Resident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "id_number", length = 20)
    private String idNumber;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    /**
     * THUONG_TRU, TAM_TRU, TAM_VANG, ... (thường trú, tạm trú, tạm vắng)
     */
    @Column(name = "residency_status", nullable = false, length = 30)
    private String residencyStatus = "THUONG_TRU";

    @Column(length = 255)
    private String note;

    public Long getId() { return id; }
    public Household getHousehold() { return household; }
    public void setHousehold(Household household) { this.household = household; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getIdNumber() { return idNumber; }
    public void setIdNumber(String idNumber) { this.idNumber = idNumber; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public String getResidencyStatus() { return residencyStatus; }
    public void setResidencyStatus(String residencyStatus) { this.residencyStatus = residencyStatus; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
