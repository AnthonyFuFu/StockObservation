package com.anthonyfu.controller.admin;

import java.util.Arrays;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.model.OrderStatus;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.MembershipService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 訂單：確認收款後會員才能觀看課程 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/orders")
public class AdminOrderController {

    private final MembershipService membershipService;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String status, Model model) {
        OrderStatus filter = Arrays.stream(OrderStatus.values()).filter(s -> s.name().equals(status)).findFirst().orElse(null);
        model.addAttribute("status", filter);
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("orders", membershipService.orders(filter, 200));
        return "admin/orders";
    }

    @PostMapping("/{id}/paid")
    public Mono<String> paid(@PathVariable Long id, @AuthenticationPrincipal LoginUser admin, ServerWebExchange exchange) {
        return handle(id, true, admin, exchange);
    }

    @PostMapping("/{id}/cancel")
    public Mono<String> cancel(@PathVariable Long id, @AuthenticationPrincipal LoginUser admin, ServerWebExchange exchange) {
        return handle(id, false, admin, exchange);
    }

    private Mono<String> handle(Long id, boolean paid, LoginUser admin, ServerWebExchange exchange) {
        return membershipService.handle(id, paid, admin).flatMap(done -> done
                ? Flash.done(exchange, "/admin/orders", "訂單 " + id + (paid ? " 已確認收款，課程已開通" : " 已取消"))
                : Flash.failed(exchange, "/admin/orders", "訂單 " + id + " 已經處理過了"));
    }
}
