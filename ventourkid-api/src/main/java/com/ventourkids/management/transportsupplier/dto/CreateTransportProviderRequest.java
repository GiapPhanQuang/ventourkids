package com.ventourkids.management.transportsupplier.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateTransportProviderRequest {
    @NotBlank
    @Size(max = 200)
    private String name;

    @Size(max = 200)
    private String contactPersonFullName;

    @Size(max = 10)
    private String contactPersonGender;

    @Size(max = 200)
    private String contact;

    @Size(max = 500)
    private String address;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContactPersonFullName() {
        return contactPersonFullName;
    }

    public void setContactPersonFullName(String contactPersonFullName) {
        this.contactPersonFullName = contactPersonFullName;
    }

    public String getContactPersonGender() {
        return contactPersonGender;
    }

    public void setContactPersonGender(String contactPersonGender) {
        this.contactPersonGender = contactPersonGender;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }
}
