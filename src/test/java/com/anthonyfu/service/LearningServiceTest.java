package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.NoSuchElementException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.model.view.ProgressView;
import com.anthonyfu.model.view.ReviewView;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.support.DatabaseFixture;

import reactor.test.StepVerifier;

@DataR2dbcTest
@Import({ LearningService.class, AccessService.class, CatalogService.class })
@DisplayName("LearningService：課程進度與評價")
class LearningServiceTest {

    @Autowired
    private DatabaseClient db;
    @Autowired
    private LearningService learningService;
    @Autowired
    private CatalogService catalogService;

    private DatabaseFixture fixture;
    private LoginUser student;
    private LoginUser visitor;
    private LoginUser teacher;
    private Long course;
    private Long lesson;

    @BeforeEach
    void setUp() {
        fixture = new DatabaseFixture(db);
        fixture.clean();
        student = fixture.user("test_student", "MEMBER");
        visitor = fixture.user("test_visitor", "MEMBER");
        teacher = fixture.user("test_teacher", "MENTOR");
        course = fixture.course("test_course", fixture.mentor("test_mentor", teacher, true), 100, true);
        lesson = fixture.lesson(course, "test_1.mp4", false);
        fixture.lesson(course, "test_2.mp4", false);
        fixture.paidOrder(student, course);
    }

    @AfterEach
    void tearDown() {
        fixture.clean();
    }

    @Test
    @DisplayName("標記完成與取消，重複標記不會出錯")
    void progress_completeAndReopen() {
        learningService.complete(student, course, lesson).block();
        learningService.complete(student, course, lesson).block();
        assertThat(learningService.completedLessons(student, course).block()).containsExactly(lesson);
        StepVerifier.create(learningService.progressOf(student)).expectNext(new ProgressView(course, 1, 2)).verifyComplete();

        learningService.reopen(student, lesson).block();
        assertThat(learningService.completedLessons(student, course).block()).isEmpty();
    }

    @Test
    @DisplayName("沒有開通的會員不能記錄進度；單元不屬於這門課時回報找不到")
    void complete_withoutAccess_isRejected() {
        StepVerifier.create(learningService.complete(visitor, course, lesson)).verifyError(ResponseStatusException.class);
        StepVerifier.create(learningService.complete(student, course, -1L)).verifyError(NoSuchElementException.class);
    }

    @Test
    @DisplayName("評價可以修改，課程顯示平均分數；自己的評價會標示")
    void review_updatesAverage() {
        learningService.review(student, course, 2, "普通").block();
        learningService.review(student, course, 5, " 很清楚 ").block();

        ReviewView review = learningService.reviewsOf(course, student).single().block();
        assertThat(review.comment()).isEqualTo("很清楚");
        assertThat(review.mine()).isTrue();
        assertThat(learningService.reviewsOf(course, null).single().block().mine()).isFalse();
        assertThat(catalogService.publishedCourse(course).block()).satisfies(c -> {
            assertThat(c.rating()).isEqualTo(5.0);
            assertThat(c.reviews()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("只有付款的學員可以評價，講師也不能評自己的課；內容要符合規定")
    void review_invalid_isRejected() {
        StepVerifier.create(learningService.review(visitor, course, 5, "")).verifyError(ResponseStatusException.class);
        StepVerifier.create(learningService.review(teacher, course, 5, "")).verifyError(ResponseStatusException.class);
        StepVerifier.create(learningService.review(student, course, 6, "")).verifyError(IllegalArgumentException.class);
        StepVerifier.create(learningService.review(student, course, 5, "字".repeat(501))).verifyError(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("自己或後台刪除評價")
    void deleteReview_removes() {
        learningService.review(student, course, 3, null).block();
        learningService.deleteOwnReview(visitor, course).block();
        Long id = learningService.reviewsOf(course, null).single().block().id();

        learningService.deleteReview(course, id).block();
        StepVerifier.create(learningService.reviewsOf(course, null)).verifyComplete();
    }
}
