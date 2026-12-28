package com.anthonyfu.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec;

import com.anthonyfu.model.entity.User;
import com.anthonyfu.repository.UserRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.security.ReloadingSecurityContextRepository;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthController：註冊與登入")
class AuthControllerTest {

    private static final String PASSWORD = "correct-horse";

    @Mock
    private ReactiveAuthenticationManager authenticationManager;
    @Mock
    private ReloadingSecurityContextRepository contexts;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthController authController;

    private ResponseSpec post(String path, Object body) {
        return ControllerTestClient.of(authController, null).post().uri(path).bodyValue(body).exchange();
    }

    private void givenSignInWorks() {
        when(contexts.save(any(), any())).thenReturn(Mono.empty());
        when(userRepository.touchLastLogin(any())).thenReturn(Mono.just(1));
    }

    @Test
    @DisplayName("GET /auth/me：沒有登入時欄位為 null")
    void me_returnsCurrentUser() {
        ControllerTestClient.of(authController, null).get().uri("/auth/me").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.username").isEmpty();
        ControllerTestClient.of(authController, TestUsers.MEMBER).get().uri("/auth/me").exchange()
                .expectBody().jsonPath("$.username").isEqualTo("member").jsonPath("$.role").isEqualTo("MEMBER").jsonPath("$.password").doesNotExist();
    }

    @Test
    @DisplayName("POST /auth/logout")
    void logout_returnsNoContent() {
        post("/auth/logout", Map.of()).expectStatus().isNoContent();
    }

    @Nested
    @DisplayName("POST /auth/login")
    class Login {

        @Test
        @DisplayName("成功後儲存登入狀態並記錄登入時間")
        void login_correct_savesContext() {
            LoginUser user = TestUsers.MEMBER;
            when(authenticationManager.authenticate(any())).thenReturn(Mono.just(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities())));
            givenSignInWorks();

            post("/auth/login", Map.of("username", "member", "password", PASSWORD))
                    .expectStatus().isOk().expectBody().jsonPath("$.displayName").isEqualTo("一般會員");

            verify(contexts).save(any(), any());
            verify(userRepository).touchLastLogin(user.id());
        }

        @Test
        @DisplayName("失敗時不說明是帳號還是密碼錯誤")
        void login_wrong_returnsBadRequest() {
            when(authenticationManager.authenticate(any())).thenReturn(Mono.error(new BadCredentialsException("bad")));

            post("/auth/login", Map.of("username", "member", "password", "wrong"))
                    .expectStatus().isBadRequest().expectBody().jsonPath("$.message").isEqualTo("帳號或密碼不正確");
            verify(contexts, never()).save(any(), any());
        }
    }

    @Nested
    @DisplayName("POST /auth/register")
    class Register {

        private Map<String, String> form(String username, String email, String name, String password) {
            return Map.of("username", username, "email", email, "displayName", name, "password", password);
        }

        @Test
        @DisplayName("成功：密碼加密、角色固定為一般會員，並直接登入")
        void register_valid_createsMember() {
            when(userRepository.existsByUsername("amy_01")).thenReturn(Mono.just(false));
            when(userRepository.existsByEmailIgnoreCase("amy@example.com")).thenReturn(Mono.just(false));
            when(passwordEncoder.encode(PASSWORD)).thenReturn("hashed");
            when(userRepository.save(any())).thenAnswer(call -> Mono.just(((User) call.getArgument(0)).toBuilder().id(7L).build()));
            givenSignInWorks();

            post("/auth/register", form(" amy_01 ", "amy@example.com", "艾咪", PASSWORD))
                    .expectStatus().isCreated().expectBody().jsonPath("$.username").isEqualTo("amy_01");

            ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(saved.capture());
            assertThat(saved.getValue()).extracting(User::getPasswordHash, User::getRole, User::getIsActive).containsExactly("hashed", "MEMBER", true);
        }

        @ParameterizedTest(name = "{4}")
        @CsvSource({
                "amy,        a@b.co,  艾咪, correct-horse, 帳號請用 4 到 30 個英文、數字或底線",
                "艾咪艾咪,   a@b.co,  艾咪, correct-horse, 帳號請用 4 到 30 個英文、數字或底線",
                "amy_01,     not-mail, 艾咪, correct-horse, Email 格式不正確",
                "amy_01,     a@b.co,  '  ', correct-horse, 請填寫 50 個字以內的顯示名稱",
                "amy_01,     a@b.co,  艾咪, short,         密碼至少 10 個字元，最長 72 個英數字" })
        @DisplayName("資料格式不正確時說明原因，不查詢資料庫")
        void register_invalid_returnsBadRequest(String username, String email, String name, String password, String message) {
            post("/auth/register", form(username, email, name, password))
                    .expectStatus().isBadRequest().expectBody().jsonPath("$.message").isEqualTo(message);
            verifyNoInteractions(userRepository);
        }

        @Test
        @DisplayName("密碼超過 bcrypt 上限（72 位元組）時拒絕，中文以位元組計算")
        void register_passwordTooLong_returnsBadRequest() {
            post("/auth/register", form("amy_01", "a@b.co", "艾咪", "密".repeat(25))).expectStatus().isBadRequest();
        }

        @ParameterizedTest(name = "帳號重複 {0}、Email 重複 {1}")
        @CsvSource({ "true, false, 這個帳號已經有人使用", "false, true, 這個 Email 已經註冊過" })
        @DisplayName("帳號或 Email 已被使用")
        void register_taken_returnsBadRequest(boolean username, boolean email, String message) {
            when(userRepository.existsByUsername(anyString())).thenReturn(Mono.just(username));
            when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(Mono.just(email));

            post("/auth/register", form("amy_01", "a@b.co", "艾咪", PASSWORD))
                    .expectStatus().isBadRequest().expectBody().jsonPath("$.message").isEqualTo(message);
            verify(userRepository, never()).save(any());
        }
    }
}
