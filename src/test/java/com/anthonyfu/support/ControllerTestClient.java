package com.anthonyfu.support;

import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.web.reactive.result.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.thymeleaf.spring6.SpringWebFluxTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import com.anthonyfu.exception.GlobalExceptionHandler;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.security.ReloadingSecurityContextRepository;

import reactor.core.publisher.Mono;

/** 只啟動單一 Controller 的 WebTestClient，不載入 Spring 容器；網址權限由 SecurityConfigTest 測試 */
public final class ControllerTestClient {

    private ControllerTestClient() {
    }

    /** user 為 null 代表沒有登入 */
    public static WebTestClient of(Object controller, LoginUser user) {
        return WebTestClient.bindToController(controller)
                .controllerAdvice(new GlobalExceptionHandler(templates()))
                .argumentResolvers(resolvers -> resolvers.addCustomResolver(
                        new AuthenticationPrincipalArgumentResolver(ReactiveAdapterRegistry.getSharedInstance())))
                .webFilter((exchange, chain) -> user == null ? chain.filter(exchange) : chain.filter(exchange).contextWrite(
                        ReactiveSecurityContextHolder.withSecurityContext(Mono.just(ReloadingSecurityContextRepository.contextOf(user)))))
                .build();
    }

    private static SpringWebFluxTemplateEngine templates() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        var engine = new SpringWebFluxTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }
}
