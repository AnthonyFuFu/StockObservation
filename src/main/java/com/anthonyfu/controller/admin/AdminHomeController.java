package com.anthonyfu.controller.admin;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ServerWebExchange;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.ISpringWebFluxTemplateEngine;

import com.anthonyfu.handler.ChatWebSocketHandler;
import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.repository.MentorRepository;
import com.anthonyfu.repository.UserRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.security.ReloadingSecurityContextRepository;
import com.anthonyfu.service.AdminReportService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.MembershipService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 後台登入、總覽、開直播、直播監看與修改自己的密碼 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin")
public class AdminHomeController {

    private final AdminReportService reportService;
    private final MembershipService membershipService;
    private final LiveRoomService liveRoomService;
    private final ChatWebSocketHandler chatHandler;
    private final UserRepository userRepository;
    private final MentorRepository mentorRepository;
    private final PasswordEncoder passwordEncoder;
    private final ReloadingSecurityContextRepository contexts;
    private final ISpringWebFluxTemplateEngine templates;

    /** 登入表單的送出由 Spring Security 處理 */
    @GetMapping("/login")
    public String login(@AuthenticationPrincipal LoginUser user) {
        return user != null && (user.isAdmin() || user.isMentor()) ? "redirect:/admin" : "admin/login";
    }

    @GetMapping
    public String home(@AuthenticationPrincipal LoginUser user, Model model) {
        if (!user.isAdmin()) return "redirect:/admin/broadcast"; // 專家只使用開直播
        // Mono、Flux 可以直接放進 Model，畫面產生前會自動取得結果
        model.addAttribute("summary", reportService.summary());
        model.addAttribute("ranking", reportService.mentorRanking(5));
        model.addAttribute("orders", membershipService.orders(null, 6));
        model.addAttribute("rooms", rooms());
        return "admin/home";
    }

    /** 開直播，專家與管理員都能使用 */
    @GetMapping("/broadcast")
    public String broadcast(@AuthenticationPrincipal LoginUser user, Model model) {
        model.addAttribute("mentor", mentorRepository.findByUserId(user.id()));
        return "admin/broadcast";
    }

    @GetMapping("/live")
    public String live(Model model) {
        model.addAttribute("rooms", rooms());
        return "admin/live";
    }

    /** 直播清單有變動時，以 SSE 推送重新產生好的 HTML 片段，瀏覽器直接換上，不必重新整理 */
    @ResponseBody
    @GetMapping(value = "/live/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> liveStream() {
        return Flux.interval(Duration.ZERO, Duration.ofSeconds(3)).onBackpressureDrop()
                .concatMap(tick -> rooms())
                .distinctUntilChanged()
                .map(rooms -> ServerSentEvent.builder(templates.process("admin/live", Set.of("rooms"), new Context(Locale.TAIWAN, Map.of("rooms", rooms)))).build());
    }

    @PostMapping("/live/{roomId}/close")
    public Mono<String> close(@PathVariable String roomId, ServerWebExchange exchange) {
        return liveRoomService.closeRoom(roomId).then(Flash.done(exchange, "/admin/live", "已結束直播間 " + roomId));
    }

    @GetMapping("/password")
    public String password() {
        return "admin/password";
    }

    @PostMapping("/password")
    public Mono<String> changePassword(PasswordForm form, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        String error = !passwordEncoder.matches(form.current(), user.password()) ? "目前的密碼不正確"
                : form.next().length() < 12 || form.next().getBytes().length > 72 ? "新密碼至少 12 個字元，最長 72 個英數字"
                : !form.next().equals(form.confirm()) ? "兩次輸入的新密碼不同" : null;
        if (error != null) return Flash.failed(exchange, "/admin/password", error);
        return userRepository.findById(user.id())
                .flatMap(entity -> userRepository.save(entity.toBuilder().passwordHash(passwordEncoder.encode(form.next())).build()))
                // 其他裝置的登入會失效，這一台換成新的登入狀態
                .flatMap(entity -> contexts.save(exchange, ReloadingSecurityContextRepository.contextOf(LoginUser.of(entity))))
                .then(Flash.done(exchange, "/admin/password", "密碼已更新，其他裝置需要重新登入"));
    }

    public record PasswordForm(String current, String next, String confirm) {
        public PasswordForm {
            current = current == null ? "" : current;
            next = next == null ? "" : next;
        }
    }

    private Mono<List<LiveRoom>> rooms() {
        return liveRoomService.getLiveRooms().map(room -> room.withViewerCount(chatHandler.getViewerCount(room.roomId()))).collectList();
    }
}
