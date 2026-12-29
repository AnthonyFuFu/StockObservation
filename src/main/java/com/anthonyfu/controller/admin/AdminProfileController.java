package com.anthonyfu.controller.admin;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.controller.admin.AdminMentorController.Form;
import com.anthonyfu.model.entity.Mentor;
import com.anthonyfu.repository.MentorRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.MentorScopeService;
import com.anthonyfu.service.VideoService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 專家修改自己的介紹；登入帳號、順序與是否顯示由管理員設定 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/profile")
public class AdminProfileController {

    private static final String NOT_LINKED = "這個帳號還沒有連結專家資料，請聯絡管理員";

    private final MentorScopeService mentorScope;
    private final MentorRepository mentorRepository;
    private final VideoService videoService;

    @GetMapping
    public Mono<String> edit(@AuthenticationPrincipal LoginUser user, Model model, ServerWebExchange exchange) {
        return mentorScope.ownMentor(user).map(mentor -> edit(Form.of(mentor), mentor, model))
                .switchIfEmpty(Flash.failed(exchange, "/admin/broadcast", NOT_LINKED));
    }

    @PostMapping
    public Mono<String> save(@Valid @ModelAttribute("form") Form form, BindingResult errors, @AuthenticationPrincipal LoginUser user, Model model,
            ServerWebExchange exchange) {
        return mentorScope.ownMentor(user).flatMap(mentor -> {
            if (errors.hasErrors()) return Mono.just(edit(form, mentor, model));
            return videoService.canUse(form.getIntroVideo(), mentor.getIntroVideo(), mentor.getId()).flatMap(usable -> usable
                    ? mentorRepository.save(form.applyProfileTo(mentor)).then(Flash.done(exchange, "/admin/profile", "已儲存你的介紹"))
                    : Flash.failed(exchange, "/admin/profile", "只能使用自己上傳的影片"));
        }).switchIfEmpty(Flash.failed(exchange, "/admin/broadcast", NOT_LINKED));
    }

    private String edit(Form form, Mentor mentor, Model model) {
        model.addAttribute("form", form);
        model.addAttribute("own", true);
        model.addAttribute("videos", videoService.selectable(mentor.getId(), mentor.getIntroVideo()));
        return "admin/mentor-form";
    }
}
