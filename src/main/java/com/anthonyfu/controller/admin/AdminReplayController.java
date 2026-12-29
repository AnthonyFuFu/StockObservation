package com.anthonyfu.controller.admin;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.security.LoginUser;
import com.anthonyfu.model.view.ReplayView;
import com.anthonyfu.service.MentorScopeService;
import com.anthonyfu.service.ReplayService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 直播回放；專家只看得到自己的 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/replays")
public class AdminReplayController {

    private static final String LIST = "/admin/replays";

    private final ReplayService replayService;
    private final MentorScopeService mentorScope;

    /** 沒有勾選的核取方塊不會送出，因此 published 為 null 時代表不開放 */
    public record Form(String title, Boolean published) {
    }

    @GetMapping
    public Mono<String> list(@AuthenticationPrincipal LoginUser user, Model model) {
        return mentorScope.manageable(user).map(allowed -> {
            model.addAttribute("replays", replayService.all().filter(r -> allowed.test(r.mentorId())));
            return "admin/replays";
        });
    }

    @PostMapping("/{id}")
    public Mono<String> save(@PathVariable Long id, Form form, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        if (form.title() == null || form.title().isBlank() || form.title().length() > 100) {
            return Flash.failed(exchange, LIST, "請填寫 100 個字以內的標題");
        }
        return owned(id, user)
                .flatMap(r -> replayService.update(id, form.title().trim(), Boolean.TRUE.equals(form.published())).thenReturn(r))
                .flatMap(r -> Flash.done(exchange, LIST, "已儲存「" + form.title().trim() + "」"))
                .switchIfEmpty(Flash.failed(exchange, LIST, "找不到這部回放"));
    }

    @PostMapping("/{id}/delete")
    public Mono<String> delete(@PathVariable Long id, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        return owned(id, user)
                .flatMap(r -> replayService.delete(r).thenReturn(r))
                .flatMap(r -> Flash.done(exchange, LIST, "已刪除回放與影片檔案"))
                .switchIfEmpty(Flash.failed(exchange, LIST, "找不到這部回放"));
    }

    private Mono<ReplayView> owned(Long id, LoginUser user) {
        return replayService.find(id).flatMap(r -> mentorScope.require(user, r.mentorId()).thenReturn(r));
    }
}
