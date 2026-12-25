package com.anthonyfu.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebSession;

import com.anthonyfu.model.entity.User;
import com.anthonyfu.repository.UserRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.security.ReloadingSecurityContextRepository;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 前台會員的註冊與登入（JSON）；之後的 React 專案也使用同一組 API */
@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
public class AuthController {

    private final ReactiveAuthenticationManager authenticationManager;
    private final ReloadingSecurityContextRepository contexts;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public record Login(String username, String password) {
    }

    public record Registration(String username, String email, String displayName, String password) {
    }

    /** 沒有登入時 username 與 role 為 null */
    public record Me(String username, String displayName, String role) {
        static Me of(LoginUser user) {
            return new Me(user.username(), user.displayName(), user.role());
        }
    }

    @GetMapping("/me")
    public Me me(@AuthenticationPrincipal LoginUser user) {
        return user == null ? new Me(null, null, null) : Me.of(user);
    }

    @PostMapping("/login")
    public Mono<Me> login(@RequestBody Login login, ServerWebExchange exchange) {
        return authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(login.username(), login.password()))
                .onErrorMap(AuthenticationException.class, e -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "帳號或密碼不正確"))
                .flatMap(result -> signIn((LoginUser) result.getPrincipal(), exchange));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Me> register(@RequestBody Registration form, ServerWebExchange exchange) {
        String username = text(form.username()), email = text(form.email()), name = text(form.displayName());
        String password = form.password() == null ? "" : form.password();
        require(username.matches("[A-Za-z0-9_]{4,30}"), "帳號請用 4 到 30 個英文、數字或底線");
        require(email.length() <= 100 && email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"), "Email 格式不正確");
        require(!name.isEmpty() && name.length() <= 50, "請填寫 50 個字以內的顯示名稱");
        // bcrypt 只使用前 72 個位元組
        require(password.length() >= 10 && password.getBytes().length <= 72, "密碼至少 10 個字元，最長 72 個英數字");

        return Mono.zip(userRepository.existsByUsername(username), userRepository.existsByEmailIgnoreCase(email))
                .doOnNext(taken -> {
                    require(!taken.getT1(), "這個帳號已經有人使用");
                    require(!taken.getT2(), "這個 Email 已經註冊過");
                })
                .flatMap(ok -> userRepository.save(User.builder().username(username).email(email).displayName(name)
                        .passwordHash(passwordEncoder.encode(password)).role("MEMBER").isActive(true).build()))
                .flatMap(user -> signIn(LoginUser.of(user), exchange));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> logout(WebSession session) {
        return session.invalidate();
    }

    /** 登入後更換 Session ID，避免沿用登入前的 ID */
    private Mono<Me> signIn(LoginUser user, ServerWebExchange exchange) {
        return exchange.getSession().flatMap(WebSession::changeSessionId)
                .then(contexts.save(exchange, ReloadingSecurityContextRepository.contextOf(user)))
                .then(userRepository.touchLastLogin(user.id()))
                .thenReturn(Me.of(user));
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
