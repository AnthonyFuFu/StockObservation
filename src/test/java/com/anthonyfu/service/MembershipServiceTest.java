package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.NoSuchElementException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;

import com.anthonyfu.model.OrderStatus;
import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.model.view.CourseView;
import com.anthonyfu.model.view.MentorView;
import com.anthonyfu.model.view.OrderView;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.support.DatabaseFixture;
import com.anthonyfu.support.TestUsers;

import reactor.test.StepVerifier;

/** 訂閱、訂單與觀看權限的規則寫在 SQL 裡，因此使用真正的 PostgreSQL 測試（只載入資料庫相關元件） */
@DataR2dbcTest
@Import({ MembershipService.class, CatalogService.class, AccessService.class })
@DisplayName("訂閱、訂單與觀看權限")
class MembershipServiceTest {

    @Autowired
    private DatabaseClient db;
    @Autowired
    private MembershipService membershipService;
    @Autowired
    private CatalogService catalogService;
    @Autowired
    private AccessService accessService;

    private DatabaseFixture fixture;
    private LoginUser member;
    private LoginUser teacher;
    private Long mentorId;
    private Long hiddenMentorId;
    private Long paidCourse;
    private Long freeCourse;
    private Long hiddenCourse;

    @BeforeEach
    void setUp() {
        fixture = new DatabaseFixture(db);
        fixture.clean();
        member = fixture.user("test_member", "MEMBER");
        teacher = fixture.user("test_teacher", "MENTOR");
        mentorId = fixture.mentor("test_mentor", teacher, true);
        hiddenMentorId = fixture.mentor("test_hidden", null, false);
        paidCourse = fixture.course("test_paid", mentorId, 1200, true);
        freeCourse = fixture.course("test_free", mentorId, 0, true);
        hiddenCourse = fixture.course("test_draft", mentorId, 500, false);
        fixture.lesson(paidCourse, "test_paid.mp4", false);
        fixture.lesson(paidCourse, "test_preview.mp4", true);
        fixture.lesson(hiddenCourse, "test_draft.mp4", true);
    }

    @AfterEach
    void tearDown() {
        fixture.clean();
    }

    @Nested
    @DisplayName("CatalogService：專家與課程")
    class Catalog {

        @Test
        @DisplayName("前台只看得到已上架的資料，後台看得到全部")
        void published_excludesHidden() {
            assertThat(catalogService.publishedMentors().map(MentorView::id).collectList().block()).contains(mentorId).doesNotContain(hiddenMentorId);
            assertThat(catalogService.allMentors().map(MentorView::id).collectList().block()).contains(mentorId, hiddenMentorId);
            assertThat(catalogService.publishedCourses().map(CourseView::id).collectList().block()).contains(paidCourse, freeCourse).doesNotContain(hiddenCourse);
            assertThat(catalogService.allCourses().map(CourseView::id).collectList().block()).contains(hiddenCourse);
            StepVerifier.create(catalogService.publishedMentor(hiddenMentorId)).verifyComplete();
            StepVerifier.create(catalogService.publishedCourse(hiddenCourse)).verifyComplete();
        }

        @Test
        @DisplayName("統計已上架的課程、訂閱人數、單元數與已付款的學員")
        void counts_areCalculated() {
            membershipService.subscribe(member, mentorId).block();
            membershipService.order(member, paidCourse).block();

            StepVerifier.create(catalogService.publishedMentor(mentorId)).assertNext(mentor -> {
                assertThat(mentor.courses()).isEqualTo(2);
                assertThat(mentor.subscribers()).isEqualTo(1);
            }).verifyComplete();
            StepVerifier.create(catalogService.publishedCourse(paidCourse)).assertNext(course -> {
                assertThat(course.lessons()).isEqualTo(2);
                assertThat(course.students()).isZero(); // 還沒有付款
            }).verifyComplete();
        }
    }

    @Nested
    @DisplayName("MembershipService：訂閱")
    class Subscriptions {

        @Test
        @DisplayName("訂閱後可以看直播，取消後不行；重複訂閱不會出錯")
        void subscribe_grantsLiveAccess() {
            LiveRoom room = LiveRoom.create("room001", "直播", "老師", teacher.id(), mentorId, false);
            StepVerifier.create(accessService.canWatchLive(member, room)).expectNext(false).verifyComplete();

            membershipService.subscribe(member, mentorId).block();
            membershipService.subscribe(member, mentorId).block();
            StepVerifier.create(membershipService.subscribedMentorIds(member)).expectNext(mentorId).verifyComplete();
            StepVerifier.create(accessService.canWatchLive(member, room)).expectNext(true).verifyComplete();

            membershipService.unsubscribe(member, mentorId).block();
            StepVerifier.create(accessService.canWatchLive(member, room)).expectNext(false).verifyComplete();
        }

        @Test
        @DisplayName("不能訂閱沒有上架的專家")
        void subscribe_hiddenMentor_throwsNotFound() {
            StepVerifier.create(membershipService.subscribe(member, hiddenMentorId)).verifyError(NoSuchElementException.class);
        }
    }

    @Nested
    @DisplayName("MembershipService：訂單")
    class Orders {

        private OrderView latest() {
            return membershipService.ordersOf(member).blockFirst();
        }

        @Test
        @DisplayName("付費課程等待確認收款，免費課程直接開通")
        void order_statusDependsOnPrice() {
            StepVerifier.create(membershipService.order(member, paidCourse)).expectNext(OrderStatus.PENDING).verifyComplete();
            assertThat(latest().price()).isEqualTo(1200);
            StepVerifier.create(membershipService.order(member, freeCourse)).expectNext(OrderStatus.PAID).verifyComplete();
        }

        @Test
        @DisplayName("重複下單回傳原本的狀態，不會多一張訂單")
        void order_twice_keepsOneOrder() {
            membershipService.order(member, paidCourse).block();

            StepVerifier.create(membershipService.order(member, paidCourse)).expectNext(OrderStatus.PENDING).verifyComplete();
            StepVerifier.create(membershipService.ordersOf(member).count()).expectNext(1L).verifyComplete();
        }

        @Test
        @DisplayName("不能購買沒有上架的課程")
        void order_hiddenCourse_throwsNotFound() {
            StepVerifier.create(membershipService.order(member, hiddenCourse)).verifyError(NoSuchElementException.class);
        }

        @Test
        @DisplayName("確認收款後開通，已處理的訂單不能再處理一次")
        void handle_paid_onlyOnce() {
            membershipService.order(member, paidCourse).block();

            StepVerifier.create(membershipService.handle(latest().id(), true, teacher)).expectNext(true).verifyComplete();
            StepVerifier.create(membershipService.handle(latest().id(), false, teacher)).expectNext(false).verifyComplete();
            assertThat(latest().status()).isEqualTo(OrderStatus.PAID);
            assertThat(latest().handledBy()).isEqualTo("test_teacher");
        }

        @Test
        @DisplayName("取消後可以重新下單")
        void handle_cancelled_canOrderAgain() {
            membershipService.order(member, paidCourse).block();
            membershipService.handle(latest().id(), false, teacher).block();

            StepVerifier.create(membershipService.orderStatus(member, paidCourse)).verifyComplete();
            StepVerifier.create(membershipService.order(member, paidCourse)).expectNext(OrderStatus.PENDING).verifyComplete();
        }

        @Test
        @DisplayName("後台可以依狀態列出訂單")
        void orders_filteredByStatus() {
            membershipService.order(member, paidCourse).block();
            membershipService.order(member, freeCourse).block();

            StepVerifier.create(membershipService.orders(OrderStatus.PENDING, 100).filter(o -> o.userId().equals(member.id())).map(OrderView::courseId))
                    .expectNext(paidCourse).verifyComplete();
            StepVerifier.create(membershipService.orders(null, 2).count()).expectNext(2L).verifyComplete();
        }
    }

    @Nested
    @DisplayName("AccessService：觀看權限")
    class Access {

        private void assertVideo(LoginUser user, String file, boolean allowed) {
            StepVerifier.create(accessService.canWatchVideo(user, file)).expectNext(allowed).verifyComplete();
        }

        @Test
        @DisplayName("付費影片：付款後才能看，等待付款時還不行")
        void paidVideo_requiresPayment() {
            assertVideo(null, "test_paid.mp4", false);
            assertVideo(member, "test_paid.mp4", false);

            membershipService.order(member, paidCourse).block();
            assertVideo(member, "test_paid.mp4", false);
            StepVerifier.create(accessService.canWatchCourse(member, paidCourse)).expectNext(false).verifyComplete();

            membershipService.handle(membershipService.ordersOf(member).blockFirst().id(), true, teacher).block();
            assertVideo(member, "test_paid.mp4", true);
            StepVerifier.create(accessService.canWatchCourse(member, paidCourse)).expectNext(true).verifyComplete();
        }

        @Test
        @DisplayName("試看單元與沒有放進課程的影片是公開的，未上架課程的試看不公開")
        void publicVideos_needNoLogin() {
            assertVideo(null, "test_preview.mp4", true);
            assertVideo(null, "test_not_in_any_course.mp4", true);
            assertVideo(null, "test_draft.mp4", false);
        }

        @Test
        @DisplayName("授課者本人與管理員不受限制")
        void ownerAndAdmin_canWatchEverything() {
            LiveRoom otherRoom = LiveRoom.create("room002", "直播", "其他人", -1L, null, false);
            assertVideo(teacher, "test_draft.mp4", true);
            assertVideo(TestUsers.ADMIN, "test_paid.mp4", true);
            StepVerifier.create(accessService.canWatchCourse(teacher, paidCourse)).expectNext(true).verifyComplete();
            StepVerifier.create(accessService.canWatchCourse(TestUsers.ADMIN, paidCourse)).expectNext(true).verifyComplete();
            StepVerifier.create(accessService.canWatchLive(teacher, LiveRoom.create("r", "t", "n", teacher.id(), null, false))).expectNext(true).verifyComplete();
            StepVerifier.create(accessService.canWatchLive(TestUsers.ADMIN, otherRoom)).expectNext(true).verifyComplete();
            StepVerifier.create(accessService.canWatchLive(member, otherRoom)).expectNext(false).verifyComplete();
        }
    }
}
