package com.profilenexus.policy;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PolicyRepository extends JpaRepository<Policy, Long> {

    List<Policy> findByPolicyNumberContainingIgnoreCaseAndCustomerNameContainingIgnoreCaseAndEmailContainingIgnoreCase(
            String policyNumber, String customerName, String email, Sort sort);

    Optional<Policy> findByPolicyNumberIgnoreCase(String policyNumber);

    boolean existsByPolicyNumberIgnoreCase(String policyNumber);
}
