package com.anthonyfu.controller.admin;

import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.MentorScopeService;
import com.anthonyfu.service.ScheduleService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 直播預告；專家只看得到自己的 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/schedules")
public class AdminScheduleController {

    private static final String LIST = "/admin/schedules";

    private final ScheduleService scheduleService;
    private final CatalogService catalogService;
    private final MentorScopeService mentorScope;

    /** id 為空時新增；startsAt 是台北時間 */
    public record Form(Long id, Long mentorId, String title, String description,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startsAt) {

        String error() {
            if (title == null || title.isBlank() || title.length() > 100) return "請填寫 100 個字以內的標題";
            if (description != null && description.length() > 300) return "說明最多 300 個字";
            if (startsAt == null) return "請選擇開播時間";
            return id == null && mentorId == null ? "請選擇專家" : null;
        }

        ScheduleService.Draft draft() {
            return new ScheduleService.Draft(title.trim(), description == null ? "" : description.trim(), startsAt);
        }
    }

    @GetMapping
    public Mono<String> list(@AuthenticationPrincipal LoginUser user, Model model) {
        return mentorScope.manageable(user).map(allowed -> {
            model.addAttribute("schedules", scheduleService.recent().filter(s -> allowed.test(s.mentorId())));
            model.addAttribute("mentors", catalogService.allMentors().filter(m -> allowed.test(m.id())));
            return "admin/schedules";
        });
    }

    @PostMapping
    public Mono<String> save(Form form, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        String error = form.error();
        if (error != null) return Flash.failed(exchange, LIST, error);
        Mono<Void> saved = form.id() == null
                ? mentorScope.require(user, form.mentorId()).then(Mono.defer(() -> scheduleService.create(form.mentorId(), form.draft())))
                : owned(form.id(), user).then(Mono.defer(() -> scheduleService.update(form.id(), form.draft())));
        return saved.then(Mono.defer(() -> Flash.done(exchange, LIST, "已儲存預告「" + form.title().trim() + "」")));
    }

    @PostMapping("/{id}/delete")
    public Mono<String> delete(@PathVariable Long id, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        return owned(id, user).then(Mono.defer(() -> scheduleService.delete(id))).then(Mono.defer(() -> Flash.done(exchange, LIST, "已刪除預告")));
    }

    /** 已經刪除的預告視為沒有事情要做 */
    private Mono<Void> owned(Long id, LoginUser user) {
        return scheduleService.find(id).flatMap(s -> mentorScope.require(user, s.mentorId()));
    }
}
