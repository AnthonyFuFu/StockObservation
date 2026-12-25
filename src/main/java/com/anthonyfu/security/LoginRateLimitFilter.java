package com.anthonyfu.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

/** 同一個 IP 五分鐘內最多嘗試登入或註冊 10 次，避免密碼被暴力猜測 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LoginRateLimitFilter implements WebFilter {

    private static final Set<String> PATHS = Set.of("/admin/login", "/auth/login", "/auth/register");
    private static final Duration WINDOW = Duration.ofMinutes(5);
    private static final int LIMIT = 10;

    private record Attempts(Instant resetAt, int count) {
    }

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        var request = exchange.getRequest();
        if (request.getMethod() != HttpMethod.POST || !PATHS.contains(request.getPath().pathWithinApplication().value())) {
            return chain.filter(exchange);
        }
        Instant now = Instant.now();
        attempts.values().removeIf(a -> a.resetAt().isBefore(now));
        var address = request.getRemoteAddress();
        String ip = address == null ? "unknown" : address.getHostString();
        Attempts current = attempts.merge(ip, new Attempts(now.plus(WINDOW), 1),
                (old, first) -> new Attempts(old.resetAt(), old.count() + 1));
        if (current.count() > LIMIT) {
            exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(Duration.between(now, current.resetAt()).toSeconds()));
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    }
}
