package com.anthonyfu.config;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.HEAD;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import java.net.URI;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UserDetailsRepositoryReactiveAuthenticationManager;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.userdetails.ReactiveUserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.server.DelegatingServerAuthenticationEntryPoint;
import org.springframework.security.web.server.DelegatingServerAuthenticationEntryPoint.DelegateEntry;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.authentication.HttpStatusServerEntryPoint;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authentication.DelegatingServerAuthenticationSuccessHandler;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationSuccessHandler;
import org.springframework.security.web.server.authentication.logout.RedirectServerLogoutSuccessHandler;
import org.springframework.security.web.server.csrf.CookieServerCsrfTokenRepository;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.security.web.server.csrf.ServerCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.server.csrf.ServerCsrfTokenRequestHandler;
import org.springframework.security.web.server.csrf.XorServerCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.server.header.ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy;
import org.springframework.security.web.server.header.XFrameOptionsServerHttpHeadersWriter.Mode;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;

import com.anthonyfu.repository.UserRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.security.ReloadingSecurityContextRepository;

import reactor.core.publisher.Mono;

/**
 * 登入與權限。後台（/admin）沒登入時導向登入頁；前台 API 沒登入時回 401，由前端處理。
 * 沒有列出的寫入動作一律拒絕，新增 API 時要在這裡開放。
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    /** 前台與後台都不使用行內 script；字型來自 Google Fonts */
    private static final String CSP = "default-src 'self'; script-src 'self'; worker-src 'self' blob:; "
            + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src https://fonts.gstatic.com; "
            + "img-src 'self' data:; media-src 'self' blob:; connect-src 'self'; "
            + "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http, ReloadingSecurityContextRepository contexts, UserRepository users) {
        var admin = ServerWebExchangeMatchers.pathMatchers("/admin/**");
        var entryPoint = new DelegatingServerAuthenticationEntryPoint(
                new DelegateEntry(admin, new RedirectServerAuthenticationEntryPoint("/admin/login")));
        entryPoint.setDefaultEntryPoint(new HttpStatusServerEntryPoint(HttpStatus.UNAUTHORIZED));
        var logoutSuccess = new RedirectServerLogoutSuccessHandler();
        logoutSuccess.setLogoutSuccessUrl(URI.create("/api/admin/login"));

        return http
                .securityContextRepository(contexts)
                .authorizeExchange(auth -> auth
                        // 後台
                        .pathMatchers("/admin/login", "/admin/assets/**").permitAll()
                        // 專家可以開直播並管理自己的內容；能不能動某一筆資料由 MentorScopeService 檢查
                        .pathMatchers("/admin", "/admin/broadcast/**", "/admin/password", "/admin/logout", "/admin/profile", "/admin/schedules/**",
                                "/admin/replays/**", "/admin/courses/**", "/admin/videos/**", "/video/admin/upload").hasAnyRole("MENTOR", "ADMIN")
                        .pathMatchers("/admin/**", "/video/admin/**", "/video/remote").hasRole("ADMIN")
                        // 直播：開台限專家；畫面與聊天室要登入，是否已訂閱由 AccessService 檢查
                        .pathMatchers(POST, "/rooms").hasAnyRole("MENTOR", "ADMIN")
                        .pathMatchers(DELETE, "/rooms/*").hasAnyRole("MENTOR", "ADMIN")
                        .pathMatchers("/live/*/*", "/ws/chat").authenticated()
                        // 會員
                        .pathMatchers("/auth/**").permitAll()
                        .pathMatchers("/me/**").authenticated()
                        .pathMatchers(POST, "/mentors/*/subscription", "/courses/*/order").authenticated()
                        .pathMatchers(DELETE, "/mentors/*/subscription", "/courses/*/review", "/courses/*/lessons/*/completion").authenticated()
                        .pathMatchers(PUT, "/courses/*/review", "/courses/*/lessons/*/completion").authenticated()
                        // 其他只開放讀取；股票、報價、概念股、匯入的寫入限管理員
                        .pathMatchers(GET, "/**").permitAll()
                        .pathMatchers(HEAD, "/**").permitAll()
                        .pathMatchers("/stocks/**", "/quotes/**", "/concept-categories/**", "/concept-relations/**", "/import/**").hasRole("ADMIN")
                        .anyExchange().denyAll())
                .formLogin(form -> form
                        .loginPage("/admin/login")
                        .authenticationSuccessHandler(new DelegatingServerAuthenticationSuccessHandler(
                                (exchange, login) -> users.touchLastLogin(((LoginUser) login.getPrincipal()).id()).then(),
                                new RedirectServerAuthenticationSuccessHandler("/admin"))))
                .logout(logout -> logout.logoutUrl("/admin/logout").logoutSuccessHandler(logoutSuccess))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieServerCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new FormOrHeaderCsrfHandler()))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CSP))
                        .referrerPolicy(policy -> policy.policy(ReferrerPolicy.SAME_ORIGIN))
                        .frameOptions(frame -> frame.mode(Mode.DENY))
                        .hsts(hsts -> hsts.maxAge(Duration.ofDays(180)).includeSubdomains(false)))
                .addFilterAfter(csrfCookieFilter(), SecurityWebFiltersOrder.CSRF)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    ReactiveUserDetailsService userDetailsService(UserRepository users) {
        return username -> users.findByUsername(username).map(LoginUser::of);
    }

    @Bean
    ReactiveAuthenticationManager authenticationManager(ReactiveUserDetailsService users, PasswordEncoder encoder) {
        var manager = new UserDetailsRepositoryReactiveAuthenticationManager(users);
        manager.setPasswordEncoder(encoder);
        return manager;
    }

    /** CSRF Token 是延遲產生的，訂閱後才會寫入 XSRF-TOKEN Cookie，前端送出請求時帶在 X-XSRF-TOKEN 標頭 */
    private static WebFilter csrfCookieFilter() {
        return (exchange, chain) -> {
            Mono<CsrfToken> token = exchange.getAttribute(CsrfToken.class.getName());
            return token == null ? chain.filter(exchange) : token.then(chain.filter(exchange));
        };
    }

    /** 後台表單送的是遮罩過的 Token（防 BREACH 攻擊），前端標頭送的是 Cookie 原值 */
    private static class FormOrHeaderCsrfHandler implements ServerCsrfTokenRequestHandler {

        private final XorServerCsrfTokenRequestAttributeHandler masked = new XorServerCsrfTokenRequestAttributeHandler();
        private final ServerCsrfTokenRequestAttributeHandler plain = new ServerCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(ServerWebExchange exchange, Mono<CsrfToken> token) {
            masked.handle(exchange, token);
        }

        @Override
        public Mono<String> resolveCsrfTokenValue(ServerWebExchange exchange, CsrfToken token) {
            boolean header = exchange.getRequest().getHeaders().getFirst(token.getHeaderName()) != null;
            return header ? plain.resolveCsrfTokenValue(exchange, token) : masked.resolveCsrfTokenValue(exchange, token);
        }
    }
}
