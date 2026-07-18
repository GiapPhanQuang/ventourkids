package com.ventourkids.management.destination.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request body for updating a destination partner. Same fields as create —
 * intentionally NO status field: lifecycle changes go through the dedicated
 * activate()/deactivate() endpoints (KTBMS-DESTINATION-EDS-001 §8.2).
 */
public class UpdateDestinationRequest {

    @NotBlank
    @Size(max = 200)
    private String name;

    @Size(max = 200)
    private String contactFullName;

    @Size(max = 20)
    private String phone;

    @Email
    @Size(max = 254)
    private String email;

    @Size(max = 500)
    private String address;

    private BigDecimal lastUpdatedPrice;

    @DecimalMin(value = "-90.0")
    @DecimalMax(value = "90.0")
    private Double latitude;

    @DecimalMin(value = "-180.0")
    @DecimalMax(value = "180.0")
    private Double longitude;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContactFullName() {
        return contactFullName;
    }

    public void setContactFullName(String contactFullName) {
        this.contactFullName = contactFullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public BigDecimal getLastUpdatedPrice() {
        return lastUpdatedPrice;
    }

    public void setLastUpdatedPrice(BigDecimal lastUpdatedPrice) {
        this.lastUpdatedPrice = lastUpdatedPrice;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }
}
