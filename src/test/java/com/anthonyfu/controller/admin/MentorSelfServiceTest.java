package com.anthonyfu.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.ui.ConcurrentModel;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.model.entity.Course;
import com.anthonyfu.model.entity.CourseLesson;
import com.anthonyfu.model.entity.Video;
import com.anthonyfu.repository.CourseLessonRepository;
import com.anthonyfu.repository.CourseRepository;
import com.anthonyfu.repository.MentorRepository;
import com.anthonyfu.repository.VideoRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.ScheduleService;
import com.anthonyfu.support.DatabaseFixture;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** 專家自助後台的資料範圍：直接改表單內容或網址，也不能動到別人的資料 */
@SpringBootTest
@DisplayName("專家自助後台：只能管理自己的內容")
class MentorSelfServiceTest {

    @Autowired
    private DatabaseClient db;
    @Autowired
    private AdminCourseController courses;
    @Autowired
    private AdminVideoController videos;
    @Autowired
    private AdminScheduleController schedules;
    @Autowired
    private AdminReplayController replays;
    @Autowired
    private AdminProfileController profile;
    @Autowired
    private ScheduleService scheduleService;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private CourseLessonRepository lessonRepository;
    @Autowired
    private MentorRepository mentorRepository;
    @Autowired
    private VideoRepository videoRepository;

    private DatabaseFixture fixture;
    private MockServerWebExchange exchange;
    private LoginUser mentor;
    private Long ownId;
    private Long otherId;
    private Long ownCourse;
    private Long otherCourse;

    @BeforeEach
    void setUp() {
        fixture = new DatabaseFixture(db);
        fixture.clean();
        exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/"));
        mentor = fixture.user("test_mentor", "MENTOR");
        ownId = fixture.mentor("test_own", mentor, true);
        otherId = fixture.mentor("test_other", null, true);
        ownCourse = fixture.course("test_mine", ownId, 100, false);
        otherCourse = fixture.course("test_theirs", otherId, 100, true);
        fixture.lesson(otherCourse, "test_paid.mp4", false);
        fixture.video("test_own.mp4", ownId);
    }

    @AfterEach
    void tearDown() {
        fixture.clean();
    }

    private static void assertForbidden(Mono<?> action) {
        StepVerifier.create(action).verifyErrorSatisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(403));
    }

    private String message() {
        return ((Flash) exchange.getSession().block().getAttribute(Flash.KEY)).message();
    }

    private Mono<String> saveCourse(Long id, Long mentorId, LoginUser user) {
        var form = new AdminCourseController.Form();
        form.setId(id);
        form.setMentorId(mentorId);
        form.setTitle("test_改過");
        form.setSummary("說明");
        form.setPrice(100);
        form.setPublished(true);
        return courses.save(form, new BeanPropertyBindingResult(form, "form"), user, new ConcurrentModel(), exchange);
    }

    private Mono<String> saveLesson(Long course, String video, LoginUser user) {
        var form = new AdminCourseController.LessonForm();
        form.setTitle("單元");
        form.setVideoFilename(video);
        return courses.saveLesson(course, form, user, exchange);
    }

    @Test
    @DisplayName("可以修改自己的課程，但不能自行上架；管理員可以")
    void course_publishIsAdminOnly() {
        saveCourse(ownCourse, ownId, mentor).block();
        assertThat(courseRepository.findById(ownCourse).block()).satisfies(c -> {
            assertThat(c.getTitle()).isEqualTo("test_改過");
            assertThat(c.getIsPublished()).isFalse();
        });

        saveCourse(null, ownId, mentor).block();
        assertThat(courseRepository.findAll().filter(c -> c.getMentorId().equals(ownId)).map(Course::getIsPublished).collectList().block()).containsExactly(false, false);

        saveCourse(ownCourse, ownId, TestUsers.ADMIN).block();
        assertThat(courseRepository.findById(ownCourse).block().getIsPublished()).isTrue();
    }

    @Test
    @DisplayName("不能查看、修改、刪除別人的課程，也不能把課程轉給別人")
    void course_others_areForbidden() {
        assertForbidden(courses.edit(otherCourse, mentor, new ConcurrentModel(), exchange));
        assertForbidden(saveCourse(otherCourse, ownId, mentor));
        assertForbidden(saveCourse(ownCourse, otherId, mentor));
        assertForbidden(courses.delete(otherCourse, mentor, exchange));
        assertForbidden(saveLesson(otherCourse, null, mentor));
        assertForbidden(courses.deleteReview(ownCourse, 1L, mentor, exchange));
        assertThat(courseRepository.findById(otherCourse).block().getTitle()).isEqualTo("test_theirs");
    }

    @Test
    @DisplayName("不能把別人的付費影片放進自己的課程或介紹；自己上傳的可以")
    void video_others_cannotBeUsed() {
        saveLesson(ownCourse, "test_paid.mp4", mentor).block();
        assertThat(message()).isEqualTo("只能使用自己上傳的影片");
        assertThat(lessonRepository.findByCourseIdOrderBySortOrderAscIdAsc(ownCourse).collectList().block()).isEmpty();

        var form = AdminMentorController.Form.of(mentorRepository.findById(ownId).block());
        form.setIntroVideo("test_paid.mp4");
        profile.save(form, new BeanPropertyBindingResult(form, "form"), mentor, new ConcurrentModel(), exchange).block();
        assertThat(mentorRepository.findById(ownId).block().getIntroVideo()).isNull();

        saveLesson(ownCourse, "test_own.mp4", mentor).block();
        assertThat(lessonRepository.findByCourseIdOrderBySortOrderAscIdAsc(ownCourse).map(CourseLesson::getVideoFilename).collectList().block()).containsExactly("test_own.mp4");
    }

    @Test
    @DisplayName("不能修改或刪除別人與管理員上傳的影片")
    void video_others_areForbidden() {
        assertForbidden(videos.delete("test_paid.mp4", mentor, exchange));
        assertThat(videoRepository.findByFilename("test_paid.mp4").block()).isNotNull();
        videos.delete("test_own.mp4", mentor, exchange).block();
        assertThat(videoRepository.findByFilename("test_own.mp4").block()).isNull();
    }

    @Test
    @DisplayName("預告：只能新增、修改與刪除自己的，內容不正確時顯示原因")
    void schedule_onlyOwn() {
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        assertForbidden(schedules.save(new AdminScheduleController.Form(null, otherId, "test", "", start), mentor, exchange));
        schedules.save(new AdminScheduleController.Form(null, ownId, " ", "", start), mentor, exchange).block();
        assertThat(message()).contains("標題");

        schedules.save(new AdminScheduleController.Form(null, ownId, "test_預告", null, start), mentor, exchange).block();
        Long id = scheduleService.recent().filter(s -> s.mentorId().equals(ownId)).single().block().id();
        schedules.save(new AdminScheduleController.Form(id, null, "test_改期", null, start), mentor, exchange).block();
        assertThat(scheduleService.find(id).block().title()).isEqualTo("test_改期");
        schedules.delete(id, mentor, exchange).block();

        scheduleService.create(otherId, new ScheduleService.Draft("test_別人", "", start)).block();
        Long others = scheduleService.recent().filter(s -> s.mentorId().equals(otherId)).single().block().id();
        assertForbidden(schedules.delete(others, mentor, exchange));
    }

    @Test
    @DisplayName("回放：只能修改與刪除自己的")
    void replay_onlyOwn() {
        Long own = fixture.replay("test_own", "test_r1.mp4", ownId, true), others = fixture.replay("test_others", "test_r2.mp4", otherId, true);

        assertForbidden(replays.save(others, new AdminReplayController.Form("test_x", true), mentor, exchange));
        assertForbidden(replays.delete(others, mentor, exchange));
        replays.save(own, new AdminReplayController.Form("test_新標題", null), mentor, exchange).block();
        assertThat(message()).isEqualTo("已儲存「test_新標題」");
        replays.delete(own, mentor, exchange).block();
        assertThat(videoRepository.findByFilename("test_r1.mp4").block()).isNull();
    }

    @Test
    @DisplayName("修改自己的介紹時，不能改變登入帳號、順序與是否顯示")
    void profile_keepsAdminSettings() {
        var form = AdminMentorController.Form.of(mentorRepository.findById(ownId).block());
        form.setHeadline("新的介紹");
        form.setUserId(null);
        form.setSortOrder(99);
        form.setPublished(false);
        profile.save(form, new BeanPropertyBindingResult(form, "form"), mentor, new ConcurrentModel(), exchange).block();

        assertThat(mentorRepository.findById(ownId).block()).satisfies(m -> {
            assertThat(m.getHeadline()).isEqualTo("新的介紹");
            assertThat(m.getUserId()).isEqualTo(mentor.id());
            assertThat(m.getIsPublished()).isTrue();
            assertThat(m.getSortOrder()).isNotEqualTo(99);
        });
    }

    @Test
    @DisplayName("我的介紹只列出自己的影片；還沒有連結專家的帳號回到開直播頁並說明原因")
    void profile_page() {
        var model = new ConcurrentModel();
        assertThat(profile.edit(mentor, model, exchange).block()).isEqualTo("admin/mentor-form");
        assertThat(((Flux<?>) model.getAttribute("videos")).cast(Video.class).map(Video::getFilename).collectList().block()).containsExactly("test_own.mp4");

        LoginUser unlinked = fixture.user("test_unlinked", "MENTOR");
        assertThat(profile.edit(unlinked, model, exchange).block()).isEqualTo("redirect:/admin/broadcast");
        assertThat(message()).contains("還沒有連結專家");
    }
}
