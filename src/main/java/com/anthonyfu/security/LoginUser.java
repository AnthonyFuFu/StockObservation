package com.anthonyfu.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.anthonyfu.model.entity.User;

/** 目前登入的會員 */
public record LoginUser(Long id, String username, String password, String displayName, String role, boolean active)
        implements UserDetails {

    public static LoginUser of(User user) {
        String name = user.getDisplayName() == null ? user.getUsername() : user.getDisplayName();
        return new LoginUser(user.getId(), user.getUsername(), user.getPasswordHash(), name, user.getRole(),
                Boolean.TRUE.equals(user.getIsActive()));
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    public boolean isMentor() {
        return "MENTOR".equals(role);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    /** 不輸出密碼雜湊 */
    @Override
    public String toString() {
        return "LoginUser[" + username + ", " + role + "]";
    }
}
