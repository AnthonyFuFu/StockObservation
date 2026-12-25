package com.anthonyfu.controller.admin;

import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/** 重新導向後顯示一次的訊息。WebFlux 沒有 MVC 的 RedirectAttributes，因此放在 Session */
public record Flash(String message, boolean error) {

    static final String KEY = "admin.flash";

    static Mono<String> done(ServerWebExchange exchange, String url, String message) {
        return redirect(exchange, url, new Flash(message, false));
    }

    static Mono<String> failed(ServerWebExchange exchange, String url, String message) {
        return redirect(exchange, url, new Flash(message, true));
    }

    private static Mono<String> redirect(ServerWebExchange exchange, String url, Flash flash) {
        return exchange.getSession().doOnNext(session -> session.getAttributes().put(KEY, flash)).thenReturn("redirect:" + url);
    }
}
