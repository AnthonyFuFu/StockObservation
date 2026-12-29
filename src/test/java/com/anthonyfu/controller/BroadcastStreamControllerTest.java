package com.anthonyfu.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ConnectException;
import java.net.URI;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClientRequestException;

import com.anthonyfu.controller.admin.BroadcastStreamController;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.LiveStreamService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.StubWebClient;
import com.anthonyfu.support.TestUsers;

@DisplayName("BroadcastStreamController：瀏覽器推流")
class BroadcastStreamControllerTest {

    private static final String WHIP = "/admin/broadcast/room001/whip";

    private final LiveRoomService liveRoomService = new LiveRoomService(event -> { });
    private boolean mediaServerDown;
    private StubWebClient web;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        web = new StubWebClient(request -> {
            if (mediaServerDown) {
                throw new WebClientRequestException(new ConnectException("refused"), HttpMethod.POST, URI.create("http://media"), new HttpHeaders());
            }
            return request.method() == HttpMethod.POST
                    ? ClientResponse.create(HttpStatus.CREATED).header("Content-Type", "application/sdp").header("Location", "/room001/whip/abc-1").body("answer").build()
                    : ClientResponse.create(HttpStatus.NO_CONTENT).build();
        });
        var controller = new BroadcastStreamController(new LiveStreamService(web.client, "http://media:8888", "http://media:8889"), liveRoomService);
        client = ControllerTestClient.of(controller, TestUsers.MENTOR);
    }

    @Test
    @DisplayName("開始推流：轉送給 MediaMTX，連線位置改成本站網址")
    void start_isForwarded() {
        client.post().uri(WHIP).bodyValue("offer").exchange().expectStatus().isCreated()
                .expectHeader().contentType("application/sdp").expectHeader().valueEquals("Location", "whip/abc-1")
                .expectBody(String.class).isEqualTo("answer");
        assertThat(web.requests.getFirst().url()).hasToString("http://media:8889/room001/whip");
        assertThat(web.requests.getFirst().headers().getFirst("Content-Type")).isEqualTo("application/sdp");
    }

    @Test
    @DisplayName("別人正在直播的房間不能推流，自己的可以重新連線")
    void start_roomOfOthers_isForbidden() {
        liveRoomService.createRoom("room001", "直播", "別人", -1L, 10L, false).block();
        client.post().uri(WHIP).bodyValue("offer").exchange().expectStatus().isForbidden();
        assertThat(web.requests).isEmpty();

        liveRoomService.closeRoom("room001").block();
        liveRoomService.createRoom("room001", "直播", "自己", TestUsers.MENTOR.id(), 10L, false).block();
        client.post().uri(WHIP).bodyValue("offer").exchange().expectStatus().isCreated();
    }

    @Test
    @DisplayName("補送候選位址與結束推流")
    void update_isForwarded() {
        client.patch().uri(WHIP + "/abc-1").bodyValue("candidate").exchange().expectStatus().isNoContent();
        client.delete().uri(WHIP + "/abc-1").exchange().expectStatus().isNoContent();
        assertThat(web.requests).extracting(request -> request.method() + " " + request.url())
                .containsExactly("PATCH http://media:8889/room001/whip/abc-1", "DELETE http://media:8889/room001/whip/abc-1");
    }

    @Test
    @DisplayName("代號格式不正確時回 400")
    void invalidId_isBadRequest() {
        client.post().uri("/admin/broadcast/{room}/whip", "a b!").bodyValue("offer").exchange().expectStatus().isBadRequest();
        client.delete().uri(WHIP + "/{session}", "a;b?c").exchange().expectStatus().isBadRequest();
        assertThat(web.requests).isEmpty();
    }

    @Test
    @DisplayName("直播伺服器沒有啟動時回 503")
    void start_mediaServerDown_returns503() {
        mediaServerDown = true;
        client.post().uri(WHIP).bodyValue("offer").exchange().expectStatus().isEqualTo(503);
    }
}
