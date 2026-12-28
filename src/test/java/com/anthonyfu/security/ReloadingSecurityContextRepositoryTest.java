package com.anthonyfu.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;

import com.anthonyfu.model.entity.User;
import com.anthonyfu.repository.UserRepository;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReloadingSecurityContextRepository：每次請求重新確認會員狀態")
class ReloadingSecurityContextRepositoryTest {

    private static final User USER = User.builder().id(1L).username("amy").passwordHash("hash").role("MEMBER").isActive(true).build();

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ReloadingSecurityContextRepository contexts;

    private MockServerWebExchange exchange;

    @BeforeEach
    void signIn() {
        exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/"));
        contexts.save(exchange, ReloadingSecurityContextRepository.contextOf(LoginUser.of(USER))).block();
    }

    @Test
    @DisplayName("角色變更後立即套用新的權限")
    void load_roleChanged_usesNewRole() {
        when(userRepository.findById(1L)).thenReturn(Mono.just(USER.toBuilder().role("ADMIN").build()));

        StepVerifier.create(contexts.load(exchange))
                .assertNext(context -> assertThat(((LoginUser) context.getAuthentication().getPrincipal()).isAdmin()).isTrue())
                .verifyComplete();
    }

    @Test
    @DisplayName("帳號停用、改過密碼或已刪除時，原本的登入失效")
    void load_accountChanged_isSignedOut() {
        when(userRepository.findById(1L)).thenReturn(
                Mono.just(USER.toBuilder().isActive(false).build()),
                Mono.just(USER.toBuilder().passwordHash("new-hash").build()),
                Mono.empty());

        for (int i = 0; i < 3; i++) {
            StepVerifier.create(contexts.load(exchange)).verifyComplete();
        }
    }

    @Test
    @DisplayName("沒有登入，或不是會員身分時為空")
    void load_notMember_isEmpty() {
        StepVerifier.create(contexts.load(MockServerWebExchange.from(MockServerHttpRequest.get("/")))).verifyComplete();

        contexts.save(exchange, new SecurityContextImpl(new TestingAuthenticationToken("other", null))).block();
        StepVerifier.create(contexts.load(exchange)).verifyComplete();
    }
}
