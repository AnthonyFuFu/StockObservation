package com.anthonyfu.model.entity;

import java.time.LocalDateTime;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** 會員帳號；role：MEMBER 一般會員、MENTOR 專家、ADMIN 後台管理員 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Table("users")
public class User {

    @Id
    private Long id;

    private String username;
    private String email;

    /** bcrypt 雜湊，不寫進日誌 */
    @ToString.Exclude
    private String passwordHash;

    private String displayName;
    private String role;
    private Boolean isActive;

    @CreatedDate
    private LocalDateTime createdAt;
    private LocalDateTime lastLogin;
}
