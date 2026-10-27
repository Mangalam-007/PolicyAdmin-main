package com.profilenexus.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.profilenexus.dto.PolicyHistoryResponse;
import com.profilenexus.entity.Policy;
import com.profilenexus.entity.PolicyAuditEvent;
import com.profilenexus.entity.PolicyHistory;
import com.profilenexus.entity.PolicyStatus;
import com.profilenexus.entity.PolicyType;
import com.profilenexus.repository.PolicyHistoryRepository;
import com.profilenexus.repository.PolicyRepository;
import com.profilenexus.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.List;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PolicyHistoryService {

    private final PolicyHistoryRepository repository;
    private final ObjectMapper mapper;
    private final PolicyRepository policies;

    public PolicyHistoryService(PolicyHistoryRepository repository, ObjectMapper mapper,
                                PolicyRepository policies) {
        this.repository = repository;
        this.mapper = mapper;
        this.policies = policies;
    }

    @Transactional(readOnly = true)
    public List<PolicyHistoryResponse> history(Long policyId) {
        // Include soft-deleted policies: deletion must not hide their audit trail.
        if (!policies.existsById(policyId)) {
            throw new ResourceNotFoundException("No policy found with id " + policyId);
        }
        return repository.findByPolicyIdOrderByOccurredAtDescIdDesc(policyId).stream()
                .map(entry -> new PolicyHistoryResponse(
                        entry.getId(), entry.getEvent(), entry.getActor(), entry.getOccurredAt(),
                        parseSnapshot(entry.getBeforeJson()), parseSnapshot(entry.getAfterJson())))
                .toList();
    }

    private JsonNode parseSnapshot(String json) {
        if (json == null) {
            return null; // CREATE has no previous state.
        }
        try {
            JsonNode snapshot = mapper.readTree(json);
            if (snapshot == null || !snapshot.isObject()) {
                throw new IllegalStateException("Stored policy history snapshot must be a JSON object");
            }
            return snapshot;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to read stored policy history", ex);
        }
    }

    // Explicit business fields exclude JPA metadata, version, and persistence timestamps.
    private record Snapshot(String policyNumber, String customerName, String email,
                            PolicyType policyType, BigDecimal coverageAmount, BigDecimal premium,
                            PolicyStatus status, LocalDate effectiveDate, LocalDate renewalDate,
                            boolean active) {}

    public String snapshot(Policy policy) {
        Objects.requireNonNull(policy, "policy is required");
        try {
            return mapper.writeValueAsString(new Snapshot(
                    policy.getPolicyNumber(), policy.getCustomerName(), policy.getEmail(),
                    policy.getPolicyType(), normalizeAmount(policy.getCoverageAmount()),
                    normalizeAmount(policy.getPremium()),
                    policy.getStatus(), policy.getEffectiveDate(), policy.getRenewalDate(),
                    policy.isActive()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to capture policy history", ex);
        }
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        // JDBC may return 100.00 while the request contains 100: both mean the same amount.
        return amount == null ? null : amount.stripTrailingZeros();
    }

    // Never start an independent audit transaction: policy and history must commit together.
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Policy policy, PolicyAuditEvent event, String beforeJson) {
        Objects.requireNonNull(event, "audit event is required");
        if (event != PolicyAuditEvent.CREATE && beforeJson == null) {
            throw new IllegalArgumentException("A before snapshot is required for " + event);
        }
        if (event == PolicyAuditEvent.CREATE && beforeJson != null) {
            throw new IllegalArgumentException("CREATE cannot have a before snapshot");
        }
        String afterJson = snapshot(policy);
        if (afterJson.equals(beforeJson)) {
            return; // Do not record requests that leave all business fields unchanged.
        }
        repository.save(new PolicyHistory(policy.getId(), event, currentActor(), beforeJson, afterJson));
    }

    private String currentActor() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || new AuthenticationTrustResolverImpl().isAnonymous(authentication)) {
            return "SYSTEM"; // Startup or other internal operations without a signed-in user.
        }
        return authentication.getName();
    }
}
