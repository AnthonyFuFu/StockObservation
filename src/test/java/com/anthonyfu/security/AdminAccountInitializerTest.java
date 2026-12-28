package com.anthonyfu.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.anthonyfu.model.entity.User;
import com.anthonyfu.repository.UserRepository;

import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("AdminAccountInitializer：啟動時建立管理員")
class AdminAccountInitializerTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AdminAccountInitializer initializer;

    @BeforeEach
    void setUp() {
        givenConfig("boss", "long-enough-password");
        lenient().when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        lenient().when(userRepository.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        lenient().when(userRepository.existsByUsername("admin")).thenReturn(Mono.just(true));
    }

    private void givenConfig(String username, String password) {
        ReflectionTestUtils.setField(initializer, "username", username);
        ReflectionTestUtils.setField(initializer, "password", password);
    }

    @Test
    @DisplayName("還沒有管理員時，用設定的帳號建立並加密密碼")
    void run_noAdmin_createsConfiguredAdmin() {
        when(userRepository.existsByRole("ADMIN")).thenReturn(Mono.just(false));

        initializer.run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue()).extracting(User::getUsername, User::getRole, User::getPasswordHash, User::getIsActive)
                .containsExactly("boss", "ADMIN", "hashed", true);
    }

    @Test
    @DisplayName("已經有管理員時不重複建立")
    void run_adminExists_createsNothing() {
        when(userRepository.existsByRole("ADMIN")).thenReturn(Mono.just(true));

        initializer.run(null);

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("沒有設定帳號或密碼太短時不建立")
    void run_invalidConfig_createsNothing() {
        when(userRepository.existsByRole("ADMIN")).thenReturn(Mono.just(false));

        givenConfig("", "long-enough-password");
        initializer.run(null);
        givenConfig("boss", "short");
        initializer.run(null);

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("展示帳號不存在時補上")
    void run_demoAdminMissing_createsDemoAdmin() {
        when(userRepository.existsByRole("ADMIN")).thenReturn(Mono.just(true));
        when(userRepository.existsByUsername("admin")).thenReturn(Mono.just(false));

        initializer.run(null);

        verify(userRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("資料庫還沒準備好時不影響啟動")
    void run_databaseError_doesNotStopStartup() {
        when(userRepository.existsByRole("ADMIN")).thenReturn(Mono.error(new IllegalStateException("no table")));

        assertThatCode(() -> initializer.run(null)).doesNotThrowAnyException();
    }
}
