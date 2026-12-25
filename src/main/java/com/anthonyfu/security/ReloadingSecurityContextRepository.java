package com.anthonyfu.security;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.server.context.WebSessionServerSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * 登入狀態存在 Session，但每次請求都重新讀取會員資料：
 * 帳號停用、角色變更或密碼換過，原本的登入立即失效或套用新權限。
 */
@Component
@RequiredArgsConstructor
public class ReloadingSecurityContextRepository extends WebSessionServerSecurityContextRepository {

    private final UserRepository userRepository;

    @Override
    public Mono<SecurityContext> load(ServerWebExchange exchange) {
        return super.load(exchange).flatMap(context -> {
            Authentication authentication = context.getAuthentication();
            if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser user)) {
                return Mono.empty();
            }
            return userRepository.findById(user.id())
                    .map(LoginUser::of)
                    .filter(fresh -> fresh.active() && fresh.password().equals(user.password()))
                    .map(ReloadingSecurityContextRepository::contextOf);
        });
    }

    public static SecurityContext contextOf(LoginUser user) {
        return new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
    }
}
