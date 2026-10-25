package com.profilenexus.repository;

import com.profilenexus.entity.AcrRoleEntryPoint;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcrRoleEntryPointRepository
        extends JpaRepository<AcrRoleEntryPoint, AcrRoleEntryPoint.Id> {
}
