package com.profilenexus.policy.importing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Stores a preview separately from the policies that a later commit will create. */
@Entity
@Table(name = "policy_import_session")
public class PolicyImportSession {

    public enum Status { READY, INVALID, COMMITTED, EXPIRED }

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Lob
    @Column(nullable = false)
    private String previewJson;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    @Version
    private long version;

    protected PolicyImportSession() {
        // Required by JPA when loading a stored session.
    }

    public PolicyImportSession(String previewJson, boolean valid, Instant now) {
        this.previewJson = Objects.requireNonNull(previewJson);
        this.createdAt = Objects.requireNonNull(now);
        this.id = UUID.randomUUID();
        this.status = valid ? Status.READY : Status.INVALID;
        this.expiresAt = now.plus(Duration.ofMinutes(30));
    }

    public UUID getId() { return id; }
    public Status getStatus() { return status; }
    public String getPreviewJson() { return previewJson; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }
}
