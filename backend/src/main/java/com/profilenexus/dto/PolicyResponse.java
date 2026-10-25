package com.profilenexus.dto;

import com.profilenexus.entity.Policy;
import com.profilenexus.entity.PolicyStatus;
import com.profilenexus.entity.PolicyType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public class PolicyResponse {

    private final Long id;
    private final String policyNumber;
    private final boolean active;
    private final String customerName;
    private final String email;
    private final PolicyType policyType;
    private final BigDecimal coverageAmount;
    private final BigDecimal premium;
    private final PolicyStatus status;
    private final LocalDate effectiveDate;
    private final LocalDate renewalDate;
    private final Instant createdAt;
    private final Instant updatedAt;

    public PolicyResponse(Long id, String policyNumber, String customerName, String email, PolicyType policyType,
                       BigDecimal coverageAmount, BigDecimal premium, PolicyStatus status,
                       LocalDate effectiveDate, LocalDate renewalDate, Instant createdAt, Instant updatedAt,
                       boolean active) {
        this.id = id;
        this.policyNumber = policyNumber;
        this.active = active;
        this.customerName = customerName;
        this.email = email;
        this.policyType = policyType;
        this.coverageAmount = coverageAmount;
        this.premium = premium;
        this.status = status;
        this.effectiveDate = effectiveDate;
        this.renewalDate = renewalDate;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static PolicyResponse from(Policy policy) {
        return new PolicyResponse(
                policy.getId(),
                policy.getPolicyNumber(),
                policy.getCustomerName(),
                policy.getEmail(),
                policy.getPolicyType(),
                policy.getCoverageAmount(),
                policy.getPremium(),
                policy.getStatus(),
                policy.getEffectiveDate(),
                policy.getRenewalDate(),
                policy.getCreatedAt(),
                policy.getUpdatedAt(),
                policy.isActive()
        );
    }

    public Long getId() {
        return id;
    }

    public String getPolicyNumber() {
        return policyNumber;
    }

    public boolean isActive() {
        return active;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getEmail() {
        return email;
    }

    public PolicyType getPolicyType() {
        return policyType;
    }

    public BigDecimal getCoverageAmount() {
        return coverageAmount;
    }

    public BigDecimal getPremium() {
        return premium;
    }

    public PolicyStatus getStatus() {
        return status;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public LocalDate getRenewalDate() {
        return renewalDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
