package com.anthonyfu.controller.admin;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.model.entity.Course;
import com.anthonyfu.model.entity.CourseLesson;
import com.anthonyfu.repository.CourseLessonRepository;
import com.anthonyfu.repository.CourseRepository;
import com.anthonyfu.repository.VideoRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.LearningService;
import com.anthonyfu.service.MentorScopeService;
import com.anthonyfu.service.VideoService;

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

/** 課程與單元管理；專家只能管理自己的課程 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/courses")
public class AdminCourseController {

    private static final String LIST = "/admin/courses";
    private static final List<String> LEVELS = List.of("入門", "進階", "專業");

    private final CatalogService catalogService;
    private final CourseRepository courseRepository;
    private final CourseLessonRepository lessonRepository;
    private final VideoRepository videoRepository;
    private final VideoService videoService;
    private final LearningService learningService;
    private final MentorScopeService mentorScope;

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

        static Form of(Course course) {
            Form form = new Form();
            form.id = course.getId();
            form.mentorId = course.getMentorId();
            form.title = course.getTitle();
            form.summary = course.getSummary();
            form.description = course.getDescription();
            form.level = course.getLevel();
            form.price = course.getPrice();
            form.published = course.getIsPublished();
            return form;
        }

        /** 不包含上架狀態 */
        Course applyTo(Course course) {
            course.setMentorId(mentorId);
            course.setTitle(title.trim());
            course.setSummary(summary.trim());
            course.setDescription(description);
            course.setLevel(level);
            course.setPrice(price);
            return course;
        }
    }

    @Data
    public static class LessonForm {
        private Long id;
        private String title;
        private String videoFilename;
        private boolean preview;
        private Integer sortOrder;

        boolean isTitleValid() {
            return title != null && !title.isBlank() && title.length() <= 100;
        }

        CourseLesson applyTo(CourseLesson lesson) {
            lesson.setTitle(title.trim());
            lesson.setVideoFilename(videoFilename == null || videoFilename.isBlank() ? null : videoFilename);
            lesson.setIsPreview(preview);
            lesson.setSortOrder(sortOrder == null ? 1 : sortOrder);
            return lesson;
        }
    }

    @GetMapping
    public Mono<String> list(@AuthenticationPrincipal LoginUser user, Model model) {
        return mentorScope.manageable(user).map(allowed -> {
            model.addAttribute("courses", catalogService.allCourses().filter(c -> allowed.test(c.mentorId())));
            return "admin/courses";
        });
    }

    @GetMapping("/new")
    public Mono<String> create(@AuthenticationPrincipal LoginUser user, Model model) {
        return edit(new Form(), user, model);
    }

    @GetMapping("/{id}")
    public Mono<String> edit(@PathVariable Long id, @AuthenticationPrincipal LoginUser user, Model model, ServerWebExchange exchange) {
        return owned(id, user).flatMap(course -> edit(Form.of(course), user, model))
                .switchIfEmpty(Flash.failed(exchange, LIST, "找不到這門課程"));
    }

    /** 專家不能替別人開課；上架由管理員決定，專家儲存時維持原本的狀態 */
    @PostMapping
    public Mono<String> save(@Valid @ModelAttribute("form") Form form, BindingResult errors, @AuthenticationPrincipal LoginUser user, Model model,
            ServerWebExchange exchange) {
        if (errors.hasErrors()) return edit(form, user, model);
        Mono<Course> target = form.getId() == null ? Mono.fromSupplier(AdminCourseController::draft) : owned(form.getId(), user);
        return mentorScope.require(user, form.getMentorId())
                .then(target)
                .flatMap(course -> {
                    if (user.isAdmin()) course.setIsPublished(form.isPublished());
                    return courseRepository.save(form.applyTo(course));
                })
                .flatMap(c -> Flash.done(exchange, LIST + "/" + c.getId(), "已儲存「" + c.getTitle() + "」"))
                .switchIfEmpty(Flash.failed(exchange, LIST, "找不到這門課程"));
    }

    @PostMapping("/{id}/delete")
    public Mono<String> delete(@PathVariable Long id, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        return owned(id, user)
                .flatMap(course -> courseRepository.delete(course).thenReturn(course))
                .flatMap(course -> Flash.done(exchange, LIST, "已刪除課程"))
                .switchIfEmpty(Flash.failed(exchange, LIST, "找不到這門課程"))
                .onErrorResume(DataIntegrityViolationException.class,
                        e -> Flash.failed(exchange, LIST + "/" + id, "這門課程已經有訂單，不能刪除；可以改成下架"));
    }

    /** 新增或修改單元；id 為空時新增 */
    @PostMapping("/{id}/lessons")
    public Mono<String> saveLesson(@PathVariable Long id, LessonForm form, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        String back = LIST + "/" + id;
        if (!form.isTitleValid()) return Flash.failed(exchange, back, "請填寫 100 個字以內的單元名稱");
        return owned(id, user).flatMap(course -> {
            Mono<CourseLesson> target = form.getId() == null ? Mono.fromSupplier(CourseLesson::new)
                    : lessonRepository.findById(form.getId()).filter(l -> l.getCourseId().equals(id));
            return target.flatMap(lesson -> canUse(form.getVideoFilename(), lesson.getVideoFilename(), course.getMentorId(), user).flatMap(usable -> {
                if (!usable) return Flash.failed(exchange, back, "只能使用自己上傳的影片");
                lesson.setCourseId(id);
                return lessonRepository.save(form.applyTo(lesson)).flatMap(l -> Flash.done(exchange, back, "已儲存單元「" + l.getTitle() + "」"));
            }));
        }).switchIfEmpty(Flash.failed(exchange, back, "找不到這個單元"));
    }

    @PostMapping("/{id}/lessons/{lessonId}/delete")
    public Mono<String> deleteLesson(@PathVariable Long id, @PathVariable Long lessonId, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        return owned(id, user)
                .flatMap(course -> lessonRepository.findById(lessonId)).filter(l -> l.getCourseId().equals(id)).flatMap(lessonRepository::delete)
                .then(Mono.defer(() -> Flash.done(exchange, LIST + "/" + id, "已刪除單元")));
    }

    /** 移除不適當的評價，限管理員；專家不能刪除對自己的評價 */
    @PostMapping("/{id}/reviews/{reviewId}/delete")
    public Mono<String> deleteReview(@PathVariable Long id, @PathVariable Long reviewId, @AuthenticationPrincipal LoginUser user, ServerWebExchange exchange) {
        if (!user.isAdmin()) return Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "只有管理員可以刪除評價"));
        return learningService.deleteReview(id, reviewId).then(Mono.defer(() -> Flash.done(exchange, LIST + "/" + id, "已刪除評價")));
    }

    private static Course draft() {
        Course course = new Course();
        course.setIsPublished(false);
        return course;
    }

    private Mono<Course> owned(Long id, LoginUser user) {
        return courseRepository.findById(id).flatMap(course -> mentorScope.require(user, course.getMentorId()).thenReturn(course));
    }

    private Mono<Boolean> canUse(String filename, String inUse, Long mentorId, LoginUser user) {
        return user.isAdmin() ? Mono.just(true) : videoService.canUse(filename, inUse, mentorId);
    }

    private Mono<String> edit(Form form, LoginUser user, Model model) {
        Mono<List<CourseLesson>> lessons = form.getId() == null ? Mono.just(List.of())
                : lessonRepository.findByCourseIdOrderBySortOrderAscIdAsc(form.getId()).collectList();
        return Mono.zip(mentorScope.manageable(user), lessons).flatMap(t -> catalogService.allMentors().filter(m -> t.getT1().test(m.id())).collectList().map(mentors -> {
            String[] inUse = t.getT2().stream().map(CourseLesson::getVideoFilename).toArray(String[]::new);
            model.addAttribute("form", form);
            model.addAttribute("levels", LEVELS);
            model.addAttribute("mentors", mentors);
            model.addAttribute("lessons", t.getT2());
            model.addAttribute("videos", user.isAdmin() ? videoRepository.findAllByOrderByCategoryAscTitleAsc()
                    : mentors.isEmpty() ? Flux.empty() : videoService.selectable(mentors.getFirst().id(), inUse));
            model.addAttribute("reviews", form.getId() == null ? Flux.empty() : learningService.reviewsOf(form.getId(), null));
            return "admin/course-form";
        }));
    }
}
