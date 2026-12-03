package com.realestate.portal.security;

import com.realestate.portal.user.entity.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Lightweight authenticated principal contract bridging Member 1 JWT/Auth with Member 3 services.
 */
public class AuthenticatedInvestorPrincipal implements UserDetails {

    private final Long userId;
    private final String email;
    private final String password;
    private final Role role;

    public AuthenticatedInvestorPrincipal(Long userId, String email, Role role) {
        this(userId, email, "", role);
    }

    public AuthenticatedInvestorPrincipal(Long userId, String email, String password, Role role) {
        this.userId = userId;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    public Long getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }
}
