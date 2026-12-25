package com.anthonyfu.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.anthonyfu.model.entity.User;
import com.anthonyfu.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/** 還沒有任何管理員時，用環境變數 APP_ADMIN_USERNAME、APP_ADMIN_PASSWORD 建立第一位 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAccountInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.username:}")
    private String username;

    @Value("${app.admin.password:}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        userRepository.existsByRole("ADMIN")
                .filter(exists -> !exists)
                .flatMap(none -> create())
                .doOnError(e -> log.error("無法檢查管理員帳號，請確認已執行 03_DB.sql：{}", e.getMessage()))
                .onErrorComplete()
                .block();
    }

    private Mono<User> create() {
        if (username.isBlank() || password.length() < 12) {
            log.warn("還沒有管理員帳號。請設定 APP_ADMIN_USERNAME 與 APP_ADMIN_PASSWORD（至少 12 碼）後重新啟動");
            return Mono.empty();
        }
        return userRepository.save(User.builder().username(username).email(username + "@localhost").displayName("管理員")
                        .passwordHash(passwordEncoder.encode(password)).role("ADMIN").isActive(true).build())
                .doOnNext(user -> log.info("已建立管理員帳號 {}", user.getUsername()));
    }
}
