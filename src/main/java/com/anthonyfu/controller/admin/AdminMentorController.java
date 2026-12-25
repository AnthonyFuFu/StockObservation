package com.anthonyfu.controller.admin;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.model.entity.Mentor;
import com.anthonyfu.repository.MentorRepository;
import com.anthonyfu.repository.UserRepository;
import com.anthonyfu.repository.VideoRepository;
import com.anthonyfu.service.CatalogService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 專家管理 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/mentors")
public class AdminMentorController {

    private final CatalogService catalogService;
    private final MentorRepository mentorRepository;
    private final UserRepository userRepository;
    private final VideoRepository videoRepository;

    /** 表單可以填的欄位 */
    @Data
    public static class Form {
        private Long id;
        private Long userId;
        @NotBlank(message = "請填寫姓名") @Size(max = 50, message = "最多 50 個字")
        private String name;
        @NotBlank(message = "請填寫一句話介紹") @Size(max = 100, message = "最多 100 個字")
        private String headline;
        @Size(max = 2000, message = "最多 2000 個字")
        private String bio;
        @Size(max = 200, message = "最多 200 個字")
        private String specialties;
        @Size(max = 2000, message = "最多 2000 個字")
        private String credentials;
        @NotNull(message = "請填寫年資") @Min(value = 0, message = "不能是負數") @Max(value = 80, message = "請確認年資")
        private Integer years = 0;
        private String introVideo;
        private boolean published;
        @NotNull(message = "請填寫順序")
        private Integer sortOrder = 0;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("mentors", catalogService.allMentors());
        return "admin/mentors";
    }

    @GetMapping("/new")
    public String create(Model model) {
        return edit(new Form(), model);
    }

    @GetMapping("/{id}")
    public Mono<String> edit(@PathVariable Long id, Model model, ServerWebExchange exchange) {
        return mentorRepository.findById(id).map(m -> {
            Form form = new Form();
            form.setId(id);
            form.setUserId(m.getUserId());
            form.setName(m.getName());
            form.setHeadline(m.getHeadline());
            form.setBio(m.getBio());
            form.setSpecialties(m.getSpecialties());
            form.setCredentials(m.getCredentials());
            form.setYears(m.getYears());
            form.setIntroVideo(m.getIntroVideo());
            form.setPublished(m.getIsPublished());
            form.setSortOrder(m.getSortOrder());
            return edit(form, model);
        }).switchIfEmpty(Flash.failed(exchange, "/admin/mentors", "找不到這位專家"));
    }

    @PostMapping
    public Mono<String> save(@Valid @ModelAttribute("form") Form form, BindingResult errors, Model model, ServerWebExchange exchange) {
        if (errors.hasErrors()) return Mono.just(edit(form, model));
        Mono<Mentor> target = form.getId() == null ? Mono.just(new Mentor()) : mentorRepository.findById(form.getId());
        return target.flatMap(m -> {
            m.setUserId(form.getUserId());
            m.setName(form.getName().trim());
            m.setHeadline(form.getHeadline().trim());
            m.setBio(form.getBio());
            m.setSpecialties(form.getSpecialties());
            m.setCredentials(form.getCredentials());
            m.setYears(form.getYears());
            m.setIntroVideo(form.getIntroVideo() == null || form.getIntroVideo().isBlank() ? null : form.getIntroVideo());
            m.setIsPublished(form.isPublished());
            m.setSortOrder(form.getSortOrder());
            return mentorRepository.save(m);
        }).flatMap(m -> Flash.done(exchange, "/admin/mentors", "已儲存「" + m.getName() + "」"))
                .switchIfEmpty(Flash.failed(exchange, "/admin/mentors", "找不到這位專家"))
                .onErrorResume(DataIntegrityViolationException.class, e -> {
                    errors.rejectValue("userId", "used", "這個帳號已經連結其他專家");
                    return Mono.just(edit(form, model));
                });
    }

    @PostMapping("/{id}/delete")
    public Mono<String> delete(@PathVariable Long id, ServerWebExchange exchange) {
        return mentorRepository.deleteById(id).then(Flash.done(exchange, "/admin/mentors", "已刪除專家"))
                .onErrorResume(DataIntegrityViolationException.class,
                        e -> Flash.failed(exchange, "/admin/mentors/" + id, "這位專家還有課程，不能刪除；可以改成不顯示"));
    }

    private String edit(Form form, Model model) {
        model.addAttribute("form", form);
        model.addAttribute("accounts", userRepository.findByRoleInOrderByUsername(List.of("MENTOR", "ADMIN")));
        model.addAttribute("videos", videoRepository.findAllByOrderByCategoryAscTitleAsc());
        return "admin/mentor-form";
    }
}
