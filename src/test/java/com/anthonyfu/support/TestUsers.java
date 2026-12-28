package com.anthonyfu.support;

import com.anthonyfu.security.LoginUser;

/** 測試用的登入身分 */
public final class TestUsers {

    public static final LoginUser MEMBER = new LoginUser(1L, "member", "hash", "一般會員", "MEMBER", true);
    public static final LoginUser MENTOR = new LoginUser(2L, "mentor", "hash", "專家", "MENTOR", true);
    public static final LoginUser ADMIN = new LoginUser(3L, "admin", "hash", "管理員", "ADMIN", true);

    private TestUsers() {
    }
}
