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
import java.io.Serializable;
import java.util.Objects;

/** A role-to-entry-point grant, uniquely identified by both referenced IDs. */
@Entity
@Table(name = "ACR_ROLE_ENTRY_POINT")
public class AcrRoleEntryPoint {

    @EmbeddedId
    private Id id;

    @MapsId("roleId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false, columnDefinition = "varchar(64)")
    private AcrRole role;

    @MapsId("entryPointId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "acr_entry_id", nullable = false, columnDefinition = "varchar(523)")
    private AcrEntryPoint entryPoint;

    protected AcrRoleEntryPoint() {
        // Required by JPA.
    }

    public AcrRoleEntryPoint(AcrRole role, AcrEntryPoint entryPoint) {
        this.role = Objects.requireNonNull(role, "role is required");
        this.entryPoint = Objects.requireNonNull(entryPoint, "entry point is required");
        this.id = new Id(role.getId(), entryPoint.getId());
    }

    public Id getId() { return id; }
    public AcrRole getRole() { return role; }
    public AcrEntryPoint getEntryPoint() { return entryPoint; }

    /** Composite primary key; equality uses both IDs. */
    @Embeddable
    public static class Id implements Serializable {
        private static final long serialVersionUID = 1L;

        @Column(name = "role_id", nullable = false, length = 64)
        private String roleId;

        @Column(name = "acr_entry_id", nullable = false, length = 523)
        private String entryPointId;

        protected Id() {
            // Required by JPA.
        }

        public Id(String roleId, String entryPointId) {
            this.roleId = Objects.requireNonNull(roleId, "role ID is required");
            this.entryPointId = Objects.requireNonNull(entryPointId, "entry point ID is required");
        }

        public String getRoleId() { return roleId; }
        public String getEntryPointId() { return entryPointId; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Id that)) return false;
            return Objects.equals(roleId, that.roleId) && Objects.equals(entryPointId, that.entryPointId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(roleId, entryPointId);
        }
    }
}
