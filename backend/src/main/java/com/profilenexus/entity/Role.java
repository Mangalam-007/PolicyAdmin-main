package com.profilenexus.entity;

import java.util.Set;

/** Application roles group the permissions granted to a user. */
public enum Role {
    VIEWER(Set.of(Permission.POLICY_VIEW)),
    ADMIN(Set.of(Permission.POLICY_VIEW, Permission.POLICY_UPDATE));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = Set.copyOf(permissions);
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }
}
