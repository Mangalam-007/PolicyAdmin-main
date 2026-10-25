package com.profilenexus.config;

import com.profilenexus.entity.Policy;
import com.profilenexus.entity.PolicyStatus;
import com.profilenexus.entity.PolicyType;
import com.profilenexus.repository.PolicyRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds a handful of policies on startup so the UI has something to show
 * immediately. The database is in-memory and resets on every restart,
 * which keeps things predictable while testing new features.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final PolicyRepository policyRepository;

    public DataSeeder(PolicyRepository policyRepository) {
        this.policyRepository = policyRepository;
    }

    @Override
    public void run(String... args) {
        if (policyRepository.count() > 0) {
            return;
        }

        policyRepository.save(new Policy(
            "POL-1001",
            "Maya Okafor",
            "maya.okafor@acme.dev",
            PolicyType.AUTO,
            new BigDecimal("500000"),
            new BigDecimal("1850.00"),
            PolicyStatus.ACTIVE,
            LocalDate.of(2024, 1, 10),
            LocalDate.of(2025, 1, 10)
        ));
        policyRepository.save(new Policy(
            "POL-2002",
            "Dev Patel",
            "dev.patel@acme.dev",
            PolicyType.HOME,
            new BigDecimal("750000"),
            new BigDecimal("2200.00"),
            PolicyStatus.RENEWAL_DUE,
            LocalDate.of(2023, 10, 15),
            LocalDate.of(2024, 10, 15)
        ));
        policyRepository.save(new Policy(
            "POL-3003",
            "Sofia Reyes",
            "sofia.reyes@acme.dev",
            PolicyType.HEALTH,
            new BigDecimal("1200000"),
            new BigDecimal("3600.00"),
            PolicyStatus.PENDING,
            LocalDate.of(2024, 6, 1),
            LocalDate.of(2025, 6, 1)
        ));
        policyRepository.save(new Policy(
            "POL-4004",
            "Liam Chen",
            "liam.chen@acme.dev",
            PolicyType.LIFE,
            new BigDecimal("2500000"),
            new BigDecimal("5400.00"),
            PolicyStatus.ACTIVE,
            LocalDate.of(2024, 3, 25),
            LocalDate.of(2025, 3, 25)
        ));
    }
}
