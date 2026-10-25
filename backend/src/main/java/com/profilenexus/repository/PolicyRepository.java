package com.profilenexus.repository;

import com.profilenexus.entity.Policy;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyRepository extends JpaRepository<Policy, Long> {

    List<Policy> findByIsActive(boolean isActive, Sort sort);

    List<Policy> findByIsActiveAndPolicyNumberContainingIgnoreCaseAndCustomerNameContainingIgnoreCaseAndEmailContainingIgnoreCase(
            boolean isActive, String policyNumber, String customerName, String email, Sort sort);

    Optional<Policy> findByIdAndIsActive(Long id, boolean isActive);

    List<Policy> findByPolicyNumberContainingIgnoreCaseAndCustomerNameContainingIgnoreCaseAndEmailContainingIgnoreCase(
            String policyNumber, String customerName, String email, Sort sort);

    Optional<Policy> findByPolicyNumberIgnoreCase(String policyNumber);

    boolean existsByPolicyNumberIgnoreCase(String policyNumber);
}
