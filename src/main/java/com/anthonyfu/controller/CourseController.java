package com.anthonyfu.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.model.view.CourseView;
import com.anthonyfu.repository.CourseLessonRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.CatalogService;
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

    @GetMapping
    public Flux<CourseView> list() {
        return catalogService.publishedCourses();
    }

    @GetMapping("/{id}")
    public Mono<CourseView.Detail> detail(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        Mono<Boolean> unlocked = user == null ? Mono.just(false) : accessService.canWatchCourse(user, id);
        Mono<String> status = user == null ? Mono.just("") : membershipService.orderStatus(user, id).defaultIfEmpty("");
        return catalogService.publishedCourse(id)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到這門課程")))
                .zipWith(Mono.zip(unlocked, status))
                .flatMap(t -> lessonRepository.findByCourseIdOrderBySortOrderAscIdAsc(id)
                        .map(l -> new CourseView.Lesson(l.getId(), l.getTitle(), l.getIsPreview(),
                                l.getVideoFilename() != null && (l.getIsPreview() || t.getT2().getT1())
                                        ? "/api/video/local/" + l.getVideoFilename() : null))
                        .collectList()
                        .map(lessons -> new CourseView.Detail(t.getT1(), lessons, t.getT2().getT2().isEmpty() ? null : t.getT2().getT2())));
    }

    /** 下單；回傳 PENDING（等待確認付款）或 PAID（可以觀看） */
    @PostMapping("/{id}/order")
    public Mono<Map<String, String>> order(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return membershipService.order(user, id).map(status -> Map.of("status", status));
    }
}
