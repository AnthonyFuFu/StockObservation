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

import com.anthonyfu.model.entity.Course;
import com.anthonyfu.model.entity.CourseLesson;
import com.anthonyfu.repository.CourseLessonRepository;
import com.anthonyfu.repository.CourseRepository;
import com.anthonyfu.repository.VideoRepository;
import com.anthonyfu.service.CatalogService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 課程與單元管理 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/courses")
public class AdminCourseController {

    private static final List<String> LEVELS = List.of("入門", "進階", "專業");

    private final CatalogService catalogService;
    private final CourseRepository courseRepository;
    private final CourseLessonRepository lessonRepository;
    private final VideoRepository videoRepository;

    @Data
    public static class Form {
        private Long id;
        @NotNull(message = "請選擇授課專家")
        private Long mentorId;
        @NotBlank(message = "請填寫課程名稱") @Size(max = 100, message = "最多 100 個字")
        private String title;
        @NotBlank(message = "請填寫簡短說明") @Size(max = 200, message = "最多 200 個字")
        private String summary;
        @Size(max = 5000, message = "最多 5000 個字")
        private String description;
        @Pattern(regexp = "入門|進階|專業", message = "請選擇程度")
        private String level = "入門";
        @NotNull(message = "請填寫售價") @Min(value = 0, message = "不能是負數") @Max(value = 1_000_000, message = "請確認售價")
        private Integer price;
        private boolean published;
    }

    @Data
    public static class LessonForm {
        private Long id;
        private String title;
        private String videoFilename;
        private boolean preview;
        private Integer sortOrder;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("courses", catalogService.allCourses());
        return "admin/courses";
    }

    @GetMapping("/new")
    public String create(Model model) {
        return edit(new Form(), model);
    }

    @GetMapping("/{id}")
    public Mono<String> edit(@PathVariable Long id, Model model, ServerWebExchange exchange) {
        return courseRepository.findById(id).map(c -> {
            Form form = new Form();
            form.setId(id);
            form.setMentorId(c.getMentorId());
            form.setTitle(c.getTitle());
            form.setSummary(c.getSummary());
            form.setDescription(c.getDescription());
            form.setLevel(c.getLevel());
            form.setPrice(c.getPrice());
            form.setPublished(c.getIsPublished());
            return edit(form, model);
        }).switchIfEmpty(Flash.failed(exchange, "/admin/courses", "找不到這門課程"));
    }

    @PostMapping
    public Mono<String> save(@Valid @ModelAttribute("form") Form form, BindingResult errors, Model model, ServerWebExchange exchange) {
        if (errors.hasErrors()) return Mono.just(edit(form, model));
        Mono<Course> target = form.getId() == null ? Mono.just(new Course()) : courseRepository.findById(form.getId());
        return target.flatMap(c -> {
            c.setMentorId(form.getMentorId());
            c.setTitle(form.getTitle().trim());
            c.setSummary(form.getSummary().trim());
            c.setDescription(form.getDescription());
            c.setLevel(form.getLevel());
            c.setPrice(form.getPrice());
            c.setIsPublished(form.isPublished());
            return courseRepository.save(c);
        }).flatMap(c -> Flash.done(exchange, "/admin/courses/" + c.getId(), "已儲存「" + c.getTitle() + "」"))
                .switchIfEmpty(Flash.failed(exchange, "/admin/courses", "找不到這門課程"));
    }

    @PostMapping("/{id}/delete")
    public Mono<String> delete(@PathVariable Long id, ServerWebExchange exchange) {
        return courseRepository.deleteById(id).then(Flash.done(exchange, "/admin/courses", "已刪除課程"))
                .onErrorResume(DataIntegrityViolationException.class,
                        e -> Flash.failed(exchange, "/admin/courses/" + id, "這門課程已經有訂單，不能刪除；可以改成下架"));
    }

    /** 新增或修改單元；id 為空時新增 */
    @PostMapping("/{id}/lessons")
    public Mono<String> saveLesson(@PathVariable Long id, LessonForm form, ServerWebExchange exchange) {
        String back = "/admin/courses/" + id;
        if (form.getTitle() == null || form.getTitle().isBlank() || form.getTitle().length() > 100) {
            return Flash.failed(exchange, back, "請填寫 100 個字以內的單元名稱");
        }
        Mono<CourseLesson> target = form.getId() == null ? Mono.fromSupplier(CourseLesson::new)
                : lessonRepository.findById(form.getId()).filter(l -> l.getCourseId().equals(id));
        return target.flatMap(l -> {
            l.setCourseId(id);
            l.setTitle(form.getTitle().trim());
            l.setVideoFilename(form.getVideoFilename() == null || form.getVideoFilename().isBlank() ? null : form.getVideoFilename());
            l.setIsPreview(form.isPreview());
            l.setSortOrder(form.getSortOrder() == null ? 1 : form.getSortOrder());
            return lessonRepository.save(l);
        }).flatMap(l -> Flash.done(exchange, back, "已儲存單元「" + l.getTitle() + "」"))
                .switchIfEmpty(Flash.failed(exchange, back, "找不到這個單元"));
    }

    @PostMapping("/{id}/lessons/{lessonId}/delete")
    public Mono<String> deleteLesson(@PathVariable Long id, @PathVariable Long lessonId, ServerWebExchange exchange) {
        return lessonRepository.findById(lessonId).filter(l -> l.getCourseId().equals(id)).flatMap(lessonRepository::delete)
                .then(Flash.done(exchange, "/admin/courses/" + id, "已刪除單元"));
    }

    private String edit(Form form, Model model) {
        model.addAttribute("form", form);
        model.addAttribute("levels", LEVELS);
        model.addAttribute("mentors", catalogService.allMentors());
        model.addAttribute("videos", videoRepository.findAllByOrderByCategoryAscTitleAsc());
        model.addAttribute("lessons", form.getId() == null ? Flux.empty()
                : lessonRepository.findByCourseIdOrderBySortOrderAscIdAsc(form.getId()));
        return "admin/course-form";
    }
}
