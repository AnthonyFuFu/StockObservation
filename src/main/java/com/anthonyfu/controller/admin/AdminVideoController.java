package com.anthonyfu.controller.admin;

import java.time.LocalDate;
import java.util.Arrays;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.model.entity.Video;
import com.anthonyfu.repository.VideoRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.MentorScopeService;
import com.anthonyfu.service.VideoService;
import com.anthonyfu.service.VideoUploadService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 影片管理；上傳由頁面呼叫 POST /video/admin/upload，才能顯示進度。專家只能管理自己上傳的影片 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/videos")
public class AdminVideoController {

    private final VideoService videoService;
    private final VideoUploadService uploadService;
    private final VideoRepository videoRepository;
    private final MentorScopeService mentorScope;

    public record Form(String title, String description, String category, String tags,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate releaseDate) {
    }

    @GetMapping
    public Mono<String> list(@AuthenticationPrincipal LoginUser user, Model model) {
        return mentorScope.manageable(user).map(allowed -> {
            model.addAttribute("videos", videoService.listVideos().filter(v -> allowed.test(v.getMentorId())));
            return "admin/videos";
        });
    }

    @GetMapping("/{filename}")
    public Mono<String> edit(@PathVariable String filename, @AuthenticationPrincipal LoginUser user, Model model, ServerWebExchange exchange) {
        return videoService.getVideo(filename).flatMap(v -> mentorScope.require(user, v.getMentorId()).thenReturn(v)).map(video -> {
            model.addAttribute("video", video);
            return "admin/video-form";
        }).switchIfEmpty(Flash.failed(exchange, "/admin/videos", "找不到這部影片"));
    }

    @PostMapping("/{filename}")
    public Mono<String> save(@PathVariable String filename, Form form, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        if (form.title() == null || form.title().isBlank() || form.title().length() > 200) {
            return Flash.failed(exchange, "/admin/videos/" + filename, "請填寫 200 個字以內的標題");
        }
        return owned(filename, user).flatMap(video -> {
            video.setTitle(form.title().trim());
            video.setDescription(form.description());
            video.setCategory(form.category() == null || form.category().isBlank() ? "未分類" : form.category().trim());
            video.setTags(form.tags() == null ? new String[0]
                    : Arrays.stream(form.tags().split("[,，、]")).map(String::trim).filter(t -> !t.isEmpty()).toArray(String[]::new));
            video.setReleaseDate(form.releaseDate());
            return videoRepository.save(video);
        }).flatMap(video -> Flash.done(exchange, "/admin/videos", "已儲存「" + video.getTitle() + "」"))
                .switchIfEmpty(Flash.failed(exchange, "/admin/videos", "找不到這部影片"));
    }

    @PostMapping("/{filename}/delete")
    public Mono<String> delete(@PathVariable String filename, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        return owned(filename, user)
                .flatMap(video -> uploadService.delete(filename).thenReturn(video))
                .flatMap(video -> Flash.done(exchange, "/admin/videos", "已刪除影片"))
                .switchIfEmpty(Flash.failed(exchange, "/admin/videos", "找不到這部影片"));
    }

    private Mono<Video> owned(String filename, LoginUser user) {
        return videoRepository.findByFilename(filename).flatMap(video -> mentorScope.require(user, video.getMentorId()).thenReturn(video));
    }
}
