package com.anthonyfu.controller.admin;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.reactive.result.view.CsrfRequestDataValueProcessor;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.security.LoginUser;

import reactor.core.publisher.Mono;

/** 後台每個頁面共用的資料：登入者、目前位置、提示訊息，以及表單的 CSRF Token */
@ControllerAdvice(basePackageClasses = AdminModelAdvice.class)
public class AdminModelAdvice {

    /** th:action 會自動在表單加入隱藏的 CSRF 欄位，前提是 Token 已放進這個屬性 */
    @ModelAttribute
    public Mono<CsrfToken> csrf(ServerWebExchange exchange) {
        Mono<CsrfToken> token = exchange.getAttribute(CsrfToken.class.getName());
        return token == null ? Mono.empty()
                : token.doOnNext(t -> exchange.getAttributes().put(CsrfRequestDataValueProcessor.DEFAULT_CSRF_ATTR_NAME, t));
    }

    @ModelAttribute("me")
    public LoginUser me(@AuthenticationPrincipal LoginUser user) {
        return user;
    }

    /** 目前所在的功能，例如 /admin/courses/3 為 courses */
    @ModelAttribute("section")
    public String section(ServerWebExchange exchange) {
        String[] parts = exchange.getRequest().getPath().pathWithinApplication().value().split("/");
        return parts.length > 2 ? parts[2] : "home";
    }

    @ModelAttribute("flash")
    public Mono<Flash> flash(ServerWebExchange exchange) {
        var request = exchange.getRequest();
        if (request.getMethod() != HttpMethod.GET || request.getHeaders().getAccept().contains(MediaType.TEXT_EVENT_STREAM)) {
            return Mono.empty();
        }
        return exchange.getSession().mapNotNull(session -> (Flash) session.getAttributes().remove(Flash.KEY));
    }
}
