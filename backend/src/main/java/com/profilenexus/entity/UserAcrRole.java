package com.profilenexus.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;

/** One user may have several role assignments. */
@Entity
@Table(name = "USER_ACR_ROLE", uniqueConstraints = @UniqueConstraint(
        name = "uk_user_acr_role", columnNames = {"user_id", "role_id"}))
public class UserAcrRole {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private AcrRole role;

    protected UserAcrRole() {}

    public UserAcrRole(AppUser user, AcrRole role) {
        this.user = Objects.requireNonNull(user, "user is required");
        this.role = Objects.requireNonNull(role, "role is required");
    }

    public Long getId() { return id; }
    public AppUser getUser() { return user; }
    public AcrRole getRole() { return role; }
}
