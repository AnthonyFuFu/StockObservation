package com.anthonyfu.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import com.anthonyfu.model.entity.User;

@DisplayName("LoginUser：登入身分")
class LoginUserTest {

    private static final User USER = User.builder().id(1L).username("amy").passwordHash("hash").role("ADMIN").isActive(true).build();

    @Test
    @DisplayName("沒有顯示名稱時使用帳號")
    void of_withoutDisplayName_usesUsername() {
        assertThat(LoginUser.of(USER).displayName()).isEqualTo("amy");
        assertThat(LoginUser.of(USER.toBuilder().displayName("艾咪").build()).displayName()).isEqualTo("艾咪");
    }

    @Test
    @DisplayName("角色與權限")
    void role_isExposedAsAuthority() {
        LoginUser admin = LoginUser.of(USER);
        LoginUser mentor = LoginUser.of(USER.toBuilder().role("MENTOR").build());

        assertThat(admin.isAdmin()).isTrue();
        assertThat(admin.isMentor()).isFalse();
        assertThat(mentor.isMentor()).isTrue();
        assertThat(admin.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
    }

    @Test
    @DisplayName("停用或狀態不明的帳號不能登入")
    void isEnabled_onlyWhenActive() {
        assertThat(LoginUser.of(USER).isEnabled()).isTrue();
        assertThat(LoginUser.of(USER.toBuilder().isActive(false).build()).isEnabled()).isFalse();
        assertThat(LoginUser.of(USER.toBuilder().isActive(null).build()).isEnabled()).isFalse();
    }

    @Test
    @DisplayName("轉成文字時不包含密碼雜湊")
    void toString_hidesPassword() {
        assertThat(LoginUser.of(USER)).hasToString("LoginUser[amy, ADMIN]");
    }
}
