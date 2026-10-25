package com.profilenexus.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import org.hibernate.annotations.Check;

import java.io.Serializable;
import java.util.Objects;

/** The parent role inherits the child role's access. */
@Entity
@Table(name = "ACR_ROLE_ROLE")
@Check(constraints = "parent_acr_role <> child_acr_role")
public class AcrRoleRole {

    @EmbeddedId
    private Id id;

    @MapsId("parentRoleId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_acr_role", nullable = false, columnDefinition = "varchar(64)")
    private AcrRole parentRole;

    @MapsId("childRoleId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "child_acr_role", nullable = false, columnDefinition = "varchar(64)")
    private AcrRole childRole;

    protected AcrRoleRole() {
        // Required by JPA.
    }

    public AcrRoleRole(AcrRole parentRole, AcrRole childRole) {
        this.parentRole = Objects.requireNonNull(parentRole, "parent role is required");
        this.childRole = Objects.requireNonNull(childRole, "child role is required");
        this.id = new Id(parentRole.getId(), childRole.getId());
        if (id.parentRoleId.equals(id.childRoleId)) {
            throw new IllegalArgumentException("A role cannot inherit itself");
        }
    }

    public Id getId() { return id; }
    public AcrRole getParentRole() { return parentRole; }
    public AcrRole getChildRole() { return childRole; }

    @Embeddable
    public static class Id implements Serializable {
        private static final long serialVersionUID = 1L;

        @Column(name = "parent_acr_role", nullable = false, length = 64)
        private String parentRoleId;

        @Column(name = "child_acr_role", nullable = false, length = 64)
        private String childRoleId;

        protected Id() {
            // Required by JPA.
        }

        public Id(String parentRoleId, String childRoleId) {
            this.parentRoleId = Objects.requireNonNull(parentRoleId, "parent role ID is required");
            this.childRoleId = Objects.requireNonNull(childRoleId, "child role ID is required");
        }

        public String getParentRoleId() { return parentRoleId; }
        public String getChildRoleId() { return childRoleId; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Id that)) return false;
            return Objects.equals(parentRoleId, that.parentRoleId)
                    && Objects.equals(childRoleId, that.childRoleId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(parentRoleId, childRoleId);
        }
    }
}
