package com.profilenexus.repository;

import com.profilenexus.entity.AcrRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AcrRoleRepository extends JpaRepository<AcrRole, String> {

    Optional<AcrRole> findByName(String name);
}
