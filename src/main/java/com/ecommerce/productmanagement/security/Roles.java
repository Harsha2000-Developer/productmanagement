package com.ecommerce.productmanagement.security;

import org.springframework.security.core.Authentication;

/** Role checks used where a rule depends on the caller rather than allowing or denying access. */
public final class Roles {

    /** Spring authority of the {@code admin} realm role. */
    public static final String ADMIN = "ROLE_ADMIN";

    private Roles() {}

    /**
     * Whether the caller has the {@code admin} role.
     *
     * @param caller the authenticated caller, may be {@code null}
     * @return {@code true} for admins
     */
    public static boolean isAdmin(Authentication caller) {
        return caller != null && caller.getAuthorities().stream()
                .anyMatch(authority -> ADMIN.equals(authority.getAuthority()));
    }
}
