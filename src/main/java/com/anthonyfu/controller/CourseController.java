package com.anthonyfu.controller;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.model.OrderStatus;
import com.anthonyfu.model.view.CourseView;
import com.anthonyfu.model.view.ReviewView;
import com.anthonyfu.repository.CourseLessonRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.LearningService;
import com.anthonyfu.service.MembershipService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 付費課程 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/courses")
public class CourseController {

    private final CatalogService catalogService;
    private final AccessService accessService;
    private final MembershipService membershipService;
    private final CourseLessonRepository lessonRepository;
    private final LearningService learningService;

    public record Review(int rating, String comment) {
    }

    @GetMapping
    public Flux<CourseView> list() {
        return catalogService.publishedCourses();
    }

    @GetMapping("/{id}")
    public Mono<CourseView.Detail> detail(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        Mono<Boolean> unlocked = user == null ? Mono.just(false) : accessService.canWatchCourse(user, id);
        Mono<Optional<OrderStatus>> status = user == null ? Mono.just(Optional.empty()) : membershipService.orderStatus(user, id).singleOptional();
        Mono<Set<Long>> completed = user == null ? Mono.just(Set.of()) : learningService.completedLessons(user, id);
        return catalogService.publishedCourse(id)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到這門課程")))
                .zipWith(Mono.zip(unlocked, status, completed))
                .flatMap(t -> lessonRepository.findByCourseIdOrderBySortOrderAscIdAsc(id)
                        .map(l -> new CourseView.Lesson(l.getId(), l.getTitle(), l.getIsPreview(),
                                l.getVideoFilename() != null && (l.getIsPreview() || t.getT2().getT1())
                                        ? "/api/video/local/" + l.getVideoFilename() : null, t.getT2().getT3().contains(l.getId())))
                        .collectList()
                        .map(lessons -> new CourseView.Detail(t.getT1(), lessons, t.getT2().getT2().orElse(null))));
    }

    /** 下單；回傳 PENDING（等待確認付款）或 PAID（可以觀看） */
    @PostMapping("/{id}/order")
    public Mono<Map<String, OrderStatus>> order(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return membershipService.order(user, id).map(status -> Map.of("status", status));
    }

    /** 標記單元已經看完 */
    @PutMapping("/{id}/lessons/{lessonId}/completion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> complete(@PathVariable Long id, @PathVariable Long lessonId, @AuthenticationPrincipal LoginUser user) {
        return learningService.complete(user, id, lessonId);
    }

    @DeleteMapping("/{id}/lessons/{lessonId}/completion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> reopen(@PathVariable Long id, @PathVariable Long lessonId, @AuthenticationPrincipal LoginUser user) {
        return learningService.reopen(user, lessonId);
    }

    @GetMapping("/{id}/reviews")
    public Flux<ReviewView> reviews(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return learningService.reviewsOf(id, user);
    }

    /** 新增或修改自己的評價 */
    @PutMapping("/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> review(@PathVariable Long id, @RequestBody Review review, @AuthenticationPrincipal LoginUser user) {
        return learningService.review(user, id, review.rating(), review.comment());
    }

    @DeleteMapping("/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteReview(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return learningService.deleteOwnReview(user, id);
    }
}
