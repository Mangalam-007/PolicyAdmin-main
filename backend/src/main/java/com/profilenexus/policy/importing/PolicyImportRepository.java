package com.profilenexus.policy.importing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PolicyImportRepository extends JpaRepository<PolicyImportSession, UUID> {
}
