package com.anthonyfu.controller;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anthonyfu.model.view.CourseView;
import com.anthonyfu.model.view.MentorView;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.MembershipService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("MentorController：專家與訂閱")
class MentorControllerTest {

    private static final MentorView MENTOR = new MentorView(2L, null, "林老師", "介紹", null, "財報、存股", "2015｜成立研究室\n證券分析師", 10, "intro.mp4", true, 1, 5);

    @Mock
    private CatalogService catalogService;
    @Mock
    private MembershipService membershipService;
    @Spy
    private LiveRoomService liveRoomService = new LiveRoomService(event -> { });

    @InjectMocks
    private MentorController mentorController;

    @BeforeEach
    void setUp() {
        liveRoomService.createRoom("room001", "直播", "林老師", 9L, 2L, false).block();
        liveRoomService.createRoom("admin-room", "公告", "管理員", 3L, null, false).block();
    }

    @Test
    @DisplayName("清單：專長與資歷拆成項目，附上直播中的房間")
    void list_anonymous_returnsCards() {
        when(catalogService.publishedMentors()).thenReturn(Flux.just(MENTOR));

        ControllerTestClient.of(mentorController, null).get().uri("/mentors").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$[0].specialties[1]").isEqualTo("存股")
                .jsonPath("$[0].credentials[0].period").isEqualTo("2015")
                .jsonPath("$[0].credentials[1].text").isEqualTo("證券分析師")
                .jsonPath("$[0].introVideoUrl").isEqualTo("/api/video/local/intro.mp4")
                .jsonPath("$[0].liveRoomId").isEqualTo("room001")
                .jsonPath("$[0].subscribed").isEqualTo(false);
    }

    @Test
    @DisplayName("詳細資料：只列出這位專家的課程，並顯示是否已訂閱")
    void detail_member_returnsOwnCourses() {
        when(catalogService.publishedMentor(2L)).thenReturn(Mono.just(MENTOR));
        when(membershipService.subscribedMentorIds(TestUsers.MEMBER)).thenReturn(Flux.just(2L));
        when(catalogService.publishedCourses()).thenReturn(Flux.just(course(5L, 2L), course(6L, 3L)));

        ControllerTestClient.of(mentorController, TestUsers.MEMBER).get().uri("/mentors/2").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.mentor.subscribed").isEqualTo(true)
                .jsonPath("$.courses.length()").isEqualTo(1)
                .jsonPath("$.courses[0].id").isEqualTo(5);
    }

    private static CourseView course(long id, long mentorId) {
        return new CourseView(id, mentorId, "專家", "課程", "說明", null, "入門", 0, true, 0, 0, null, 0);
    }

    @Test
    @DisplayName("找不到專家時回 404")
    void detail_unknown_returnsNotFound() {
        when(catalogService.publishedMentor(99L)).thenReturn(Mono.empty());
        lenient().when(catalogService.publishedCourses()).thenReturn(Flux.empty());

        ControllerTestClient.of(mentorController, null).get().uri("/mentors/99").exchange().expectStatus().isNotFound();
    }

    @Test
    @DisplayName("訂閱與取消訂閱")
    void subscription_usesLoginUser() {
        when(membershipService.subscribe(TestUsers.MEMBER, 2L)).thenReturn(Mono.empty());
        when(membershipService.unsubscribe(TestUsers.MEMBER, 2L)).thenReturn(Mono.empty());
        var client = ControllerTestClient.of(mentorController, TestUsers.MEMBER);

        client.post().uri("/mentors/2/subscription").exchange().expectStatus().isNoContent();
        client.delete().uri("/mentors/2/subscription").exchange().expectStatus().isNoContent();
        verify(membershipService).subscribe(TestUsers.MEMBER, 2L);
        verify(membershipService).unsubscribe(TestUsers.MEMBER, 2L);
    }
}
