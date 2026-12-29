package com.anthonyfu.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec;

import com.anthonyfu.handler.ChatWebSocketHandler;
import com.anthonyfu.model.entity.Mentor;
import com.anthonyfu.repository.MentorRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("LiveRoomController：直播間 API")
class LiveRoomControllerTest {

    /** 只在記憶體保存資料，直接使用真正的服務 */
    private final LiveRoomService liveRoomService = new LiveRoomService(event -> { });

    @Mock
    private ChatWebSocketHandler chatHandler;
    @Mock
    private MentorRepository mentorRepository;
    @Mock
    private AccessService accessService;

    private LiveRoomController liveRoomController;

    @BeforeEach
    void setUp() {
        liveRoomController = new LiveRoomController(liveRoomService, chatHandler, mentorRepository, accessService);
        Mentor mentor = new Mentor();
        mentor.setId(10L);
        mentor.setName("林老師");
        lenient().when(mentorRepository.findByUserId(any())).thenReturn(Mono.empty());
        lenient().when(mentorRepository.findByUserId(TestUsers.MENTOR.id())).thenReturn(Mono.just(mentor));
        lenient().when(chatHandler.getViewerCount("room001")).thenReturn(7);
    }

    private ResponseSpec create(LoginUser user, String roomId, String title) {
        return ControllerTestClient.of(liveRoomController, user).post().uri("/rooms?roomId={id}&title={title}", roomId, title).exchange();
    }

    @Test
    @DisplayName("專家開台：直播主名稱取自專家資料，列表附上觀看人數")
    void createRoom_mentor_usesMentorName() {
        create(TestUsers.MENTOR, "room001", " 盤前重點 ").expectStatus().isOk().expectBody()
                .jsonPath("$.streamerName").isEqualTo("林老師").jsonPath("$.title").isEqualTo("盤前重點").jsonPath("$.mentorId").isEqualTo(10);

        var anonymous = ControllerTestClient.of(liveRoomController, null);
        anonymous.get().uri("/rooms").exchange().expectBody().jsonPath("$[0].viewerCount").isEqualTo(7);
        anonymous.get().uri("/rooms/room001").exchange().expectBody().jsonPath("$.viewerCount").isEqualTo(7);
        anonymous.get().uri("/rooms/unknown").exchange().expectStatus().isNotFound();
    }

    @Test
    @DisplayName("管理員不必連結專家資料，其他帳號要先連結")
    void createRoom_withoutMentor_onlyAdmin() {
        create(TestUsers.ADMIN, "notice", "公告").expectStatus().isOk().expectBody().jsonPath("$.streamerName").isEqualTo("管理員");
        create(TestUsers.MEMBER, "room002", "直播").expectStatus().isBadRequest();
    }

    @ParameterizedTest(name = "房間 {0}、標題「{1}」")
    @CsvSource({ "ab, 直播", "room/001, 直播", "房間一, 直播", "room001, ' '" })
    @DisplayName("房間 ID 或標題不正確時回 400")
    void createRoom_invalid_returnsBadRequest(String roomId, String title) {
        create(TestUsers.MENTOR, roomId, title).expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("觀看權限：沒有登入、沒有訂閱與已訂閱")
    void access_dependsOnSubscription() {
        create(TestUsers.MENTOR, "room001", "直播");
        when(accessService.canWatchLive(any(), any())).thenReturn(Mono.just(false), Mono.just(true));

        ControllerTestClient.of(liveRoomController, null).get().uri("/rooms/room001/access").exchange()
                .expectBody().jsonPath("$.signedIn").isEqualTo(false).jsonPath("$.allowed").isEqualTo(false);
        var member = ControllerTestClient.of(liveRoomController, TestUsers.MEMBER);
        member.get().uri("/rooms/room001/access").exchange().expectBody().jsonPath("$.signedIn").isEqualTo(true).jsonPath("$.allowed").isEqualTo(false);
        member.get().uri("/rooms/room001/access").exchange().expectBody().jsonPath("$.allowed").isEqualTo(true);
    }

    @Test
    @DisplayName("只有開台者本人或管理員可以結束直播")
    void closeRoom_onlyOwnerOrAdmin() {
        create(TestUsers.MENTOR, "room001", "直播");
        LoginUser otherMentor = new LoginUser(99L, "other", "hash", "其他專家", "MENTOR", true);

        ControllerTestClient.of(liveRoomController, otherMentor).delete().uri("/rooms/room001").exchange().expectStatus().isForbidden();
        ControllerTestClient.of(liveRoomController, TestUsers.MENTOR).delete().uri("/rooms/room001").exchange().expectStatus().isOk();
        create(TestUsers.MENTOR, "room001", "直播");
        ControllerTestClient.of(liveRoomController, TestUsers.ADMIN).delete().uri("/rooms/room001").exchange().expectStatus().isOk();
        ControllerTestClient.of(liveRoomController, null).get().uri("/rooms/room001").exchange().expectStatus().isNotFound();
    }
}
