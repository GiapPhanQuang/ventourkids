package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Fields required per BR-09. */
public class CreateProposalRequest {
    @Min(1)
    private int numberOfStudents;

    private int numberOfTourGuides;

    private int numberOfTrackers;

    @NotNull
    @Positive
    private BigDecimal pricePerStudent;

    @NotNull
    @Positive
    private BigDecimal depositAmount;

    @NotNull
    @Future
    private LocalDate paymentDueDate;

    @NotNull
    @Future
    private LocalDate proposalValidUntil;

    @NotBlank
    private String paymentTerms;

    public int getNumberOfStudents() {
        return numberOfStudents;
    }

    public void setNumberOfStudents(int numberOfStudents) {
        this.numberOfStudents = numberOfStudents;
    }

    public int getNumberOfTourGuides() {
        return numberOfTourGuides;
    }

    public void setNumberOfTourGuides(int numberOfTourGuides) {
        this.numberOfTourGuides = numberOfTourGuides;
    }

    public int getNumberOfTrackers() {
        return numberOfTrackers;
    }

    public void setNumberOfTrackers(int numberOfTrackers) {
        this.numberOfTrackers = numberOfTrackers;
    }

    public BigDecimal getPricePerStudent() {
        return pricePerStudent;
    }

    public void setPricePerStudent(BigDecimal pricePerStudent) {
        this.pricePerStudent = pricePerStudent;
    }

    public BigDecimal getDepositAmount() {
        return depositAmount;
    }

    public void setDepositAmount(BigDecimal depositAmount) {
        this.depositAmount = depositAmount;
    }

    public LocalDate getPaymentDueDate() {
        return paymentDueDate;
    }

    public void setPaymentDueDate(LocalDate paymentDueDate) {
        this.paymentDueDate = paymentDueDate;
    }

    public LocalDate getProposalValidUntil() {
        return proposalValidUntil;
    }

    public void setProposalValidUntil(LocalDate proposalValidUntil) {
        this.proposalValidUntil = proposalValidUntil;
    }

    public String getPaymentTerms() {
        return paymentTerms;
    }

    public void setPaymentTerms(String paymentTerms) {
        this.paymentTerms = paymentTerms;
    }
}
