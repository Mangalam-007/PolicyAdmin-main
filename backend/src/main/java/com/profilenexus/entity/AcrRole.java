package com.profilenexus.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Locale;
import java.util.Objects;

/** A database-defined role, such as ADMIN, VIEWER, or POLICY_VIEW. */
@Entity
@Table(name = "ACR_ROLE")
public class AcrRole {
    @Id
    @Column(name = "acr_role_id", nullable = false, updatable = false, length = 64)
    private String id;

    @Column(nullable = false, unique = true, length = 64)
    private String name;

    @Column(length = 255)
    private String description;

    protected AcrRole() {}

    public AcrRole(String id, String name, String description) {
        Objects.requireNonNull(id, "role ID is required");
        if (id.isBlank() || id.length() > 64 || !id.equals(id.strip())
                || id.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Role ID must contain 1 to 64 characters without surrounding whitespace or control characters");
        }
        String normalized = Objects.requireNonNull(name, "role name is required").strip().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z][A-Z0-9_]{0,63}")) {
            throw new IllegalArgumentException("Role name must use 1 to 64 letters, numbers, or underscores and start with a letter");
        }
        this.id = id;
        this.name = normalized;
        this.description = description;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
}
