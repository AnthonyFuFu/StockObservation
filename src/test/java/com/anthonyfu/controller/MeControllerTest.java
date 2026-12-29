package com.anthonyfu.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;

import com.anthonyfu.model.AlertDirection;
import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.model.OrderStatus;
import com.anthonyfu.model.view.AlertView;
import com.anthonyfu.model.view.MentorView;
import com.anthonyfu.model.view.OrderView;
import com.anthonyfu.model.view.ProgressView;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.LearningService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.MembershipService;
import com.anthonyfu.service.PriceAlertService;
import com.anthonyfu.service.WatchlistService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("MeController：我的訂閱與課程")
class MeControllerTest {

    @Mock
    private CatalogService catalogService;
    @Mock
    private MembershipService membershipService;
    @Mock
    private LearningService learningService;
    @Mock
    private WatchlistService watchlistService;
    @Mock
    private PriceAlertService alertService;

    @Spy
    private LiveRoomService liveRoomService = new LiveRoomService(event -> { });

    @InjectMocks
    private MeController meController;

    private static MentorView mentor(long id) {
        return new MentorView(id, null, "專家" + id, "介紹", null, null, null, 3, null, true, 0, 0);
    }

    @Test
    @DisplayName("只列出已訂閱的專家與自己的訂單，並標示直播中的專家")
    void overview_returnsOwnData() {
        liveRoomService.createRoom("room001", "直播", "專家2", 9L, 2L, false).block();
        when(membershipService.subscribedMentorIds(TestUsers.MEMBER)).thenReturn(Flux.just(2L));
        when(catalogService.publishedMentors()).thenReturn(Flux.just(mentor(1), mentor(2)));
        when(learningService.progressOf(TestUsers.MEMBER)).thenReturn(Flux.just(new ProgressView(5L, 1, 4)));
        when(membershipService.ordersOf(TestUsers.MEMBER)).thenReturn(
                Flux.just(new OrderView(8L, 1L, "member", "會員", 5L, "K 線入門", "專家2", 1200, OrderStatus.PAID, null, null, null)));

        ControllerTestClient.of(meController, TestUsers.MEMBER).get().uri("/me").exchange()
                .expectStatus().isOk().expectBody()
                .jsonPath("$.mentors.length()").isEqualTo(1)
                .jsonPath("$.mentors[0].id").isEqualTo(2)
                .jsonPath("$.mentors[0].subscribed").isEqualTo(true)
                .jsonPath("$.mentors[0].liveRoomId").isEqualTo("room001")
                .jsonPath("$.orders[0].courseTitle").isEqualTo("K 線入門")
                .jsonPath("$.progress[0].completed").isEqualTo(1);
    }

    @Test
    @DisplayName("自選股：查詢、加入與移除")
    void watchlist_readAndWrite() {
        when(watchlistService.symbols(TestUsers.MEMBER)).thenReturn(Mono.just(List.of("2330")));
        when(watchlistService.add(TestUsers.MEMBER, "2317")).thenReturn(Mono.empty());
        when(watchlistService.remove(TestUsers.MEMBER, "2330")).thenReturn(Mono.empty());
        var client = ControllerTestClient.of(meController, TestUsers.MEMBER);

        client.get().uri("/me/watchlist").exchange().expectStatus().isOk().expectBody().json("[\"2330\"]");
        client.put().uri("/me/watchlist/2317").exchange().expectStatus().isNoContent();
        client.delete().uri("/me/watchlist/2330").exchange().expectStatus().isNoContent();
    }

    @Test
    @DisplayName("到價提醒：查詢、新增、標記已讀與刪除")
    void alerts_readAndWrite() {
        when(alertService.alertsOf(TestUsers.MEMBER)).thenReturn(Flux.just(new AlertView(1L, "2330", "台積電", AlertDirection.ABOVE, BigDecimal.TEN, null, null, false)));
        when(alertService.create(TestUsers.MEMBER, "2330", AlertDirection.BELOW, new BigDecimal("900.5"))).thenReturn(Mono.empty());
        when(alertService.markRead(TestUsers.MEMBER)).thenReturn(Mono.empty());
        when(alertService.delete(TestUsers.MEMBER, 1L)).thenReturn(Mono.empty());
        var client = ControllerTestClient.of(meController, TestUsers.MEMBER);

        client.get().uri("/me/alerts").exchange().expectStatus().isOk().expectBody().jsonPath("$[0].symbol").isEqualTo("2330");
        client.post().uri("/me/alerts").contentType(MediaType.APPLICATION_JSON).bodyValue("{\"symbol\":\"2330\",\"direction\":\"BELOW\",\"price\":900.5}")
                .exchange().expectStatus().isCreated();
        client.post().uri("/me/alerts/read").exchange().expectStatus().isNoContent();
        client.delete().uri("/me/alerts/1").exchange().expectStatus().isNoContent();
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "{\"symbol\":\"2330\",\"direction\":\"ABOVE\",\"price\":0}", "{\"symbol\":\"2330\",\"direction\":\"ABOVE\",\"price\":99999999}" })
    @DisplayName("提醒的價格不正確時回 400")
    void createAlert_invalid_returnsBadRequest(String body) {
        ControllerTestClient.of(meController, TestUsers.MEMBER).post().uri("/me/alerts").contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isBadRequest();
        verifyNoInteractions(alertService);
    }
}
