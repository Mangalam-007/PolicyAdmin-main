package com.profilenexus.policy.dto;

import com.profilenexus.policy.PolicyStatus;
import com.profilenexus.policy.PolicyType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public class PolicyRequest {

    @NotBlank(message = "policy number is required")
    private String policyNumber;

    @NotBlank(message = "customer name is required")
    private String customerName;

    @NotBlank(message = "email is required")
    @Email(message = "email must be a valid email address")
    private String email;

    @NotNull(message = "policy type is required")
    private PolicyType policyType;

    @NotNull(message = "coverage amount is required")
    private BigDecimal coverageAmount;

    @NotNull(message = "premium is required")
    private BigDecimal premium;

    @NotNull(message = "status is required")
    private PolicyStatus status;

    @NotNull(message = "effective date is required")
    private LocalDate effectiveDate;

    @NotNull(message = "renewal date is required")
    private LocalDate renewalDate;

    public PolicyRequest() {
    }

    public PolicyRequest(String policyNumber, String customerName, String email, PolicyType policyType,
                      BigDecimal coverageAmount, BigDecimal premium, PolicyStatus status,
                      LocalDate effectiveDate, LocalDate renewalDate) {
        this.policyNumber = policyNumber;
        this.customerName = customerName;
        this.email = email;
        this.policyType = policyType;
        this.coverageAmount = coverageAmount;
        this.premium = premium;
        this.status = status;
        this.effectiveDate = effectiveDate;
        this.renewalDate = renewalDate;
    }

    public String getPolicyNumber() {
        return policyNumber;
    }

    public void setPolicyNumber(String policyNumber) {
        this.policyNumber = policyNumber;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public PolicyType getPolicyType() {
        return policyType;
    }

    public void setPolicyType(PolicyType policyType) {
        this.policyType = policyType;
    }

    public BigDecimal getCoverageAmount() {
        return coverageAmount;
    }

    public void setCoverageAmount(BigDecimal coverageAmount) {
        this.coverageAmount = coverageAmount;
    }

    public BigDecimal getPremium() {
        return premium;
    }

    public void setPremium(BigDecimal premium) {
        this.premium = premium;
    }

    public PolicyStatus getStatus() {
        return status;
    }

    public void setStatus(PolicyStatus status) {
        this.status = status;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public void setEffectiveDate(LocalDate effectiveDate) {
        this.effectiveDate = effectiveDate;
    }

    public LocalDate getRenewalDate() {
        return renewalDate;
    }

    public void setRenewalDate(LocalDate renewalDate) {
        this.renewalDate = renewalDate;
    }
}
