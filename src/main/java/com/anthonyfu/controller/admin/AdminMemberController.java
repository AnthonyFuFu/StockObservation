package com.anthonyfu.controller.admin;

import java.util.Set;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.repository.UserRepository;
import com.anthonyfu.security.LoginUser;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 會員的角色與啟用狀態；修改後立即生效 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/members")
public class AdminMemberController {

    private final UserRepository userRepository;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("members", userRepository.search(q.trim(), 200));
        return "admin/members";
    }

    /** 沒有勾選的核取方塊不會送出，因此 active 為 null 時代表停用 */
    public record Form(String role, Boolean active) {
    }

    @PostMapping("/{id}")
    public Mono<String> save(@PathVariable Long id, Form form, @AuthenticationPrincipal LoginUser admin, ServerWebExchange exchange) {
        if (id.equals(admin.id())) return Flash.failed(exchange, "/admin/members", "不能修改自己的角色或停用自己");
        if (form.role() == null || !Set.of("MEMBER", "MENTOR", "ADMIN").contains(form.role())) {
            return Flash.failed(exchange, "/admin/members", "角色不正確");
        }
        return userRepository.findById(id)
                .flatMap(user -> userRepository.save(user.toBuilder().role(form.role()).isActive(Boolean.TRUE.equals(form.active())).build()))
                .flatMap(user -> Flash.done(exchange, "/admin/members", "已更新 " + user.getUsername()))
                .switchIfEmpty(Flash.failed(exchange, "/admin/members", "找不到這位會員"));
    }
}
