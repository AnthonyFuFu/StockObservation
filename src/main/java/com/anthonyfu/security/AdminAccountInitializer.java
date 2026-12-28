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

/**
 * 啟動時建立後台管理員：
 * 1. 還沒有任何管理員時，用環境變數 APP_ADMIN_USERNAME、APP_ADMIN_PASSWORD 建立第一位
 * 2. 展示用的超級帳號，帳號密碼寫死在這裡。正式開放使用前要刪掉 createDemoAdmin 與資料庫裡的這個帳號
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAccountInitializer implements ApplicationRunner {

    private static final String DEMO_USERNAME = "admin";
    private static final String DEMO_PASSWORD = "123456";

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
                .then(createDemoAdmin())
                .doOnError(e -> log.error("無法檢查管理員帳號，請確認已執行 stockdb.sql：{}", e.getMessage()))
                .onErrorComplete()
                .block();
    }

    private Mono<User> create() {
        if (username.isBlank() || password.length() < 12) {
            log.warn("還沒有管理員帳號。請設定 APP_ADMIN_USERNAME 與 APP_ADMIN_PASSWORD（至少 12 碼）後重新啟動");
            return Mono.empty();
        }
        return save(username, password, "管理員");
    }

    /** 已經有同名帳號時不更動，在後台改過的密碼或停用狀態會保留 */
    private Mono<User> createDemoAdmin() {
        return userRepository.existsByUsername(DEMO_USERNAME)
                .filter(exists -> !exists)
                .flatMap(none -> save(DEMO_USERNAME, DEMO_PASSWORD, "最高管理者"));
    }

    private Mono<User> save(String name, String rawPassword, String displayName) {
        return userRepository.save(User.builder().username(name).email(name + "@localhost").displayName(displayName)
                        .passwordHash(passwordEncoder.encode(rawPassword)).role("ADMIN").isActive(true).build())
                .doOnNext(user -> log.info("已建立管理員帳號 {}", user.getUsername()));
    }
}
