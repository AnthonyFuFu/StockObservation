package com.anthonyfu.controller;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.NoSuchElementException;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;

import com.anthonyfu.model.OrderStatus;
import com.anthonyfu.model.entity.CourseLesson;
import com.anthonyfu.model.view.CourseView;
import com.anthonyfu.model.view.ReviewView;
import com.anthonyfu.repository.CourseLessonRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.LearningService;
import com.anthonyfu.service.MembershipService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("CourseController：付費課程")
class CourseControllerTest {

    private static final CourseView COURSE = new CourseView(5L, 2L, "專家", "K 線入門", "說明", null, "入門", 1200, true, 2, 0, 4.5, 2);

    @Mock
    private CatalogService catalogService;
    @Mock
    private AccessService accessService;
    @Mock
    private MembershipService membershipService;
    @Mock
    private CourseLessonRepository lessonRepository;

    @Mock
    private LearningService learningService;

    @InjectMocks
    private CourseController courseController;

    @BeforeEach
    void setUp() {
        lenient().when(learningService.completedLessons(TestUsers.MEMBER, 5L)).thenReturn(Mono.just(Set.of(11L)));
        lenient().when(catalogService.publishedCourse(5L)).thenReturn(Mono.just(COURSE));
        lenient().when(lessonRepository.findByCourseIdOrderBySortOrderAscIdAsc(5L)).thenReturn(Flux.just(lesson("preview.mp4", true), lesson("paid.mp4", false), lesson(null, true)));
    }

    private static CourseLesson lesson(String video, boolean preview) {
        CourseLesson lesson = new CourseLesson();
        lesson.setId(preview ? 10L : 11L);
        lesson.setTitle("單元");
        lesson.setVideoFilename(video);
        lesson.setIsPreview(preview);
        return lesson;
    }

    private org.springframework.test.web.reactive.server.WebTestClient.BodyContentSpec detail(LoginUser user) {
        return ControllerTestClient.of(courseController, user).get().uri("/courses/5").exchange().expectStatus().isOk().expectBody();
    }

    @Test
    @DisplayName("課程清單")
    void list_returnsCourses() {
        when(catalogService.publishedCourses()).thenReturn(Flux.just(COURSE));

        ControllerTestClient.of(courseController, null).get().uri("/courses").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$[0].title").isEqualTo("K 線入門");
    }

    @Test
    @DisplayName("沒有登入時只有試看單元有影片連結")
    void detail_anonymous_onlyPreviewHasUrl() {
        detail(null).jsonPath("$.lessons[0].videoUrl").isEqualTo("/api/video/local/preview.mp4")
                .jsonPath("$.lessons[1].videoUrl").isEmpty()
                .jsonPath("$.lessons[2].videoUrl").isEmpty()
                .jsonPath("$.status").isEmpty();
    }

    @Test
    @DisplayName("等待付款時還看不到付費單元，付款後可以")
    void detail_member_dependsOnPayment() {
        when(accessService.canWatchCourse(TestUsers.MEMBER, 5L)).thenReturn(Mono.just(false), Mono.just(true));
        when(membershipService.orderStatus(TestUsers.MEMBER, 5L)).thenReturn(Mono.just(OrderStatus.PENDING), Mono.just(OrderStatus.PAID));

        detail(TestUsers.MEMBER).jsonPath("$.lessons[1].videoUrl").isEmpty().jsonPath("$.status").isEqualTo("PENDING");
        detail(TestUsers.MEMBER).jsonPath("$.lessons[1].videoUrl").isEqualTo("/api/video/local/paid.mp4").jsonPath("$.status").isEqualTo("PAID")
                .jsonPath("$.lessons[0].completed").isEqualTo(false).jsonPath("$.lessons[1].completed").isEqualTo(true);
    }

    @Test
    @DisplayName("找不到課程時回 404")
    void detail_unknown_returnsNotFound() {
        when(catalogService.publishedCourse(99L)).thenReturn(Mono.empty());

        ControllerTestClient.of(courseController, null).get().uri("/courses/99").exchange().expectStatus().isNotFound();
    }

    @Test
    @DisplayName("下單回傳狀態，課程不存在時回 404")
    void order_returnsStatus() {
        when(membershipService.order(TestUsers.MEMBER, 5L)).thenReturn(Mono.just(OrderStatus.PENDING));
        when(membershipService.order(TestUsers.MEMBER, 99L)).thenReturn(Mono.error(new NoSuchElementException("找不到這門課程")));
        var client = ControllerTestClient.of(courseController, TestUsers.MEMBER);

        client.post().uri("/courses/5/order").exchange().expectStatus().isOk().expectBody().jsonPath("$.status").isEqualTo("PENDING");
        client.post().uri("/courses/99/order").exchange().expectStatus().isNotFound();
    }

    @Test
    @DisplayName("進度與評價交給 LearningService，寫入成功時回 204")
    void progressAndReview_areSaved() {
        when(learningService.complete(TestUsers.MEMBER, 5L, 11L)).thenReturn(Mono.empty());
        when(learningService.reopen(TestUsers.MEMBER, 11L)).thenReturn(Mono.empty());
        when(learningService.review(TestUsers.MEMBER, 5L, 4, "不錯")).thenReturn(Mono.empty());
        when(learningService.deleteOwnReview(TestUsers.MEMBER, 5L)).thenReturn(Mono.empty());
        when(learningService.reviewsOf(5L, null)).thenReturn(Flux.just(new ReviewView(1L, "會員", 4, "不錯", null, false)));
        var client = ControllerTestClient.of(courseController, TestUsers.MEMBER);

        client.put().uri("/courses/5/lessons/11/completion").exchange().expectStatus().isNoContent();
        client.delete().uri("/courses/5/lessons/11/completion").exchange().expectStatus().isNoContent();
        client.put().uri("/courses/5/review").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"rating\":4,\"comment\":\"不錯\"}").exchange().expectStatus().isNoContent();
        client.delete().uri("/courses/5/review").exchange().expectStatus().isNoContent();
        ControllerTestClient.of(courseController, null).get().uri("/courses/5/reviews").exchange().expectBody().jsonPath("$[0].rating").isEqualTo(4);
    }
}
