package com.anthonyfu.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import reactor.core.publisher.Mono;

@DisplayName("LoginRateLimitFilter：登入次數限制")
class LoginRateLimitFilterTest {

    private final LoginRateLimitFilter filter = new LoginRateLimitFilter();
    private final AtomicInteger passed = new AtomicInteger();

    @BeforeEach
    void reset() {
        passed.set(0);
    }

    private MockServerWebExchange send(HttpMethod method, String path, String ip) {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.method(method, path).remoteAddress(new InetSocketAddress(ip, 1234)));
        filter.filter(exchange, next -> Mono.fromRunnable(passed::incrementAndGet)).block();
        return exchange;
    }

    @ParameterizedTest
    @ValueSource(strings = { "/admin/login", "/auth/login", "/auth/register" })
    @DisplayName("同一個 IP 第 11 次嘗試時回 429")
    void filter_overLimit_returnsTooManyRequests(String path) {
        for (int i = 0; i < 10; i++) {
            assertThat(send(HttpMethod.POST, path, "10.0.0.1").getResponse().getStatusCode()).isNull();
        }

        var blocked = send(HttpMethod.POST, path, "10.0.0.1").getResponse();

        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(Integer.parseInt(blocked.getHeaders().getFirst("Retry-After"))).isBetween(1, 300);
        assertThat(passed).hasValue(10);
    }

    @Test
    @DisplayName("不同 IP 分開計算")
    void filter_otherIp_isNotAffected() {
        for (int i = 0; i < 11; i++) {
            send(HttpMethod.POST, "/auth/login", "10.0.0.1");
        }

        assertThat(send(HttpMethod.POST, "/auth/login", "10.0.0.2").getResponse().getStatusCode()).isNull();
    }

    @Test
    @DisplayName("只限制送出登入，不影響瀏覽頁面與其他 API")
    void filter_otherRequests_areNotLimited() {
        for (int i = 0; i < 20; i++) {
            send(HttpMethod.GET, "/admin/login", "10.0.0.1");
            send(HttpMethod.POST, "/courses/1/order", "10.0.0.1");
        }

        assertThat(passed).hasValue(40);
    }
}
