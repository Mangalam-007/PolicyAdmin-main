package com.profilenexus.service;

import com.profilenexus.dto.PolicyRequest;
import com.profilenexus.dto.PolicyResponse;
import com.profilenexus.entity.Policy;
import com.profilenexus.entity.PolicyAuditEvent;
import com.profilenexus.exception.DuplicatePolicyNumberException;
import com.profilenexus.exception.InvalidPolicySortException;
import com.profilenexus.exception.PolicyDeletedException;
import com.profilenexus.exception.ResourceNotFoundException;
import com.profilenexus.repository.PolicyRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PolicyService {

    private final PolicyRepository policyRepository;
    private final PolicyHistoryService historyService;

    public PolicyService(PolicyRepository policyRepository, PolicyHistoryService historyService) {
        this.policyRepository = policyRepository;
        this.historyService = historyService;
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> list() {
        return list(null, null, null);
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> list(String name, String email, String policyNumber) {
        return list(name, email, policyNumber, null);
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> list(String name, String email, String policyNumber, String sort) {
        return listByActiveState(true, name, email, policyNumber, sort);
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> listDeleted(String name, String email, String policyNumber, String sort) {
        return listByActiveState(false, name, email, policyNumber, sort);
    }

    private List<PolicyResponse> listByActiveState(boolean isActive, String name, String email,
                                                  String policyNumber, String sort) {
        Sort policySort = parseSort(sort);
        String nameTerm = normalizeSearch(name);
        String emailTerm = normalizeSearch(email);
        String policyNumberTerm = normalizeSearch(policyNumber);
        List<Policy> policies = nameTerm.isEmpty() && emailTerm.isEmpty() && policyNumberTerm.isEmpty()
                ? policyRepository.findByIsActive(isActive, policySort)
                : policyRepository.findByIsActiveAndPolicyNumberContainingIgnoreCaseAndCustomerNameContainingIgnoreCaseAndEmailContainingIgnoreCase(
                        isActive, policyNumberTerm, nameTerm, emailTerm, policySort);
        return policies.stream()
                .map(PolicyResponse::from)
                .toList();
    }

    private String normalizeSearch(String value) {
        return value == null ? "" : value.strip();
    }

    private Sort parseSort(String sort) {
        return switch (normalizeSearch(sort)) {
            case "" -> Sort.unsorted();
            case "policyNumber", "policyNumber,asc" -> Sort.by(Sort.Direction.ASC, "policyNumber");
            case "policyNumber,desc" -> Sort.by(Sort.Direction.DESC, "policyNumber");
            default -> throw new InvalidPolicySortException(
                    "sort must be 'policyNumber', 'policyNumber,asc', or 'policyNumber,desc'");
        };
    }

    @Transactional(readOnly = true)
    public PolicyResponse get(Long id) {
        return PolicyResponse.from(findByActiveStateOrThrow(id, true));
    }

    @Transactional(readOnly = true)
    public PolicyResponse getDeleted(Long id) {
        return PolicyResponse.from(findByActiveStateOrThrow(id, false));
    }

    public PolicyResponse create(PolicyRequest request) {
        if (policyRepository.existsByPolicyNumberIgnoreCase(request.getPolicyNumber())) {
            throw new DuplicatePolicyNumberException("A policy with policy number " + request.getPolicyNumber() + " already exists");
        }
        Policy policy = new Policy(
                request.getPolicyNumber(),
                request.getCustomerName(),
                request.getEmail(),
                request.getPolicyType(),
                request.getCoverageAmount(),
                request.getPremium(),
                request.getStatus(),
                request.getEffectiveDate(),
                request.getRenewalDate()
        );
        Policy saved = policyRepository.save(policy);
        historyService.record(saved, PolicyAuditEvent.CREATE, null);
        return PolicyResponse.from(saved);
    }

    public PolicyResponse update(Long id, PolicyRequest request) {
        Policy policy = findOrThrow(id);
        if (!policy.isActive()) {
            throw new PolicyDeletedException(id);
        }

        policyRepository.findByPolicyNumberIgnoreCase(request.getPolicyNumber())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicatePolicyNumberException("A policy with policy number " + request.getPolicyNumber() + " already exists");
                });

        String beforeJson = historyService.snapshot(policy);
        policy.setPolicyNumber(request.getPolicyNumber());
        policy.setCustomerName(request.getCustomerName());
        policy.setEmail(request.getEmail());
        policy.setPolicyType(request.getPolicyType());
        policy.setCoverageAmount(request.getCoverageAmount());
        policy.setPremium(request.getPremium());
        policy.setStatus(request.getStatus());
        policy.setEffectiveDate(request.getEffectiveDate());
        policy.setRenewalDate(request.getRenewalDate());
        historyService.record(policy, PolicyAuditEvent.UPDATE, beforeJson);
        return PolicyResponse.from(policy);
    }

    public void delete(Long id) {
        Policy policy = findOrThrow(id);
        if (!policy.isActive()) {
            return;
        }
        String beforeJson = historyService.snapshot(policy);
        policy.softDelete();
        historyService.record(policy, PolicyAuditEvent.SOFT_DELETE, beforeJson);
    }

    public PolicyResponse restore(Long id) {
        Policy policy = findOrThrow(id);
        if (!policy.isActive()) {
            String beforeJson = historyService.snapshot(policy);
            policy.restore();
            historyService.record(policy, PolicyAuditEvent.RESTORE, beforeJson);
        }
        return PolicyResponse.from(policy);
    }

    private Policy findByActiveStateOrThrow(Long id, boolean isActive) {
        return policyRepository.findByIdAndIsActive(id, isActive)
                .orElseThrow(() -> new ResourceNotFoundException("No "
                        + (isActive ? "active" : "deleted") + " policy found with id " + id));
    }

    private Policy findOrThrow(Long id) {
        return policyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No policy found with id " + id));
    }
}
