package com.ventourkids.management.destination.dto;

import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationCandidate;

import java.util.UUID;

/**
 * Request body for pre-flight destination duplicate check (name, address, geo).
 */
public class DestinationDuplicateCheckRequest {

    private String name;
    private String address;
    private String phone;
    private Double latitude;
    private Double longitude;
    private UUID excludeDestinationId;

    public DestinationCandidate toCandidate() {
        return new DestinationCandidate(name, address, phone, latitude, longitude);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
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

    public UUID getExcludeDestinationId() {
        return excludeDestinationId;
    }

    public void setExcludeDestinationId(UUID excludeDestinationId) {
        this.excludeDestinationId = excludeDestinationId;
    }
}
