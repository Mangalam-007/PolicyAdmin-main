package com.profilenexus.repository;

import com.profilenexus.entity.PolicyImportSession;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PolicyImportRepository extends JpaRepository<PolicyImportSession, UUID> {

    /** Must be called within the commit service's transaction. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from PolicyImportSession session where session.id = :id")
    Optional<PolicyImportSession> findByIdForUpdate(@Param("id") UUID id);
}
