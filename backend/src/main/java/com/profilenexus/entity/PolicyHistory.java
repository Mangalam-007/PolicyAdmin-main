package com.profilenexus.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "policy_history", indexes = {
        @Index(name = "idx_policy_history_policy_id", columnList = "policy_id")
})
public class PolicyHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_id", nullable = false, updatable = false)
    private Long policyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private PolicyAuditEvent event;

    @Column(nullable = false, updatable = false, length = 255)
    private String actor;

    @Column(nullable = false, updatable = false)
    private Instant occurredAt;

    @Lob
    @Column(updatable = false)
    private String beforeJson;

    @Lob
    @Column(nullable = false, updatable = false)
    private String afterJson;

    protected PolicyHistory() {
        // JPA
    }

    public PolicyHistory(Long policyId, PolicyAuditEvent event, String actor,
                         String beforeJson, String afterJson) {
        this.policyId = Objects.requireNonNull(policyId, "policy ID is required");
        this.event = Objects.requireNonNull(event, "audit event is required");
        this.actor = Objects.requireNonNull(actor, "actor is required");
        if (actor.isBlank() || actor.length() > 255) {
            throw new IllegalArgumentException("actor must contain between 1 and 255 characters");
        }
        this.beforeJson = beforeJson;
        this.afterJson = Objects.requireNonNull(afterJson, "after snapshot is required");
        this.occurredAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getPolicyId() {
        return policyId;
    }

    public PolicyAuditEvent getEvent() {
        return event;
    }

    public String getActor() {
        return actor;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getBeforeJson() {
        return beforeJson;
    }

    public String getAfterJson() {
        return afterJson;
    }
}
