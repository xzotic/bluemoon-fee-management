package com.bluemoon.resident.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "households")
public class Household {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "apartment_id", nullable = false)
    private Apartment apartment;

    @Column(name = "head_of_household", nullable = false, length = 100)
    private String headOfHousehold;

    @Column(length = 20)
    private String phone;

    @Column(name = "move_in_date")
    private LocalDate moveInDate;

    public Long getId() { return id; }
    public Apartment getApartment() { return apartment; }
    public void setApartment(Apartment apartment) { this.apartment = apartment; }
    public String getHeadOfHousehold() { return headOfHousehold; }
    public void setHeadOfHousehold(String headOfHousehold) { this.headOfHousehold = headOfHousehold; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public LocalDate getMoveInDate() { return moveInDate; }
    public void setMoveInDate(LocalDate moveInDate) { this.moveInDate = moveInDate; }
}
