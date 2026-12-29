package com.anthonyfu.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.net.URI;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClientRequestException;

import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.LiveStreamService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.StubWebClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Mono;

@DisplayName("LiveStreamController：直播畫面")
class LiveStreamControllerTest {

    private final AccessService accessService = mock(AccessService.class);
    private final LiveRoomService liveRoomService = new LiveRoomService(event -> { });

    private HttpStatus mediaServer = HttpStatus.OK;
    private boolean mediaServerDown;
    private StubWebClient web;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        web = new StubWebClient(request -> {
            if (mediaServerDown) {
                throw new WebClientRequestException(new java.net.ConnectException("refused"), HttpMethod.GET, URI.create("http://media"), new HttpHeaders());
            }
            return ClientResponse.create(mediaServer).header("Content-Length", "4").body("data").build();
        });
        liveRoomService.createRoom("room001", "直播", "林老師", 2L, 10L, false).block();
        lenient().when(accessService.canWatchLive(any(), any())).thenReturn(Mono.just(true));
        var controller = new LiveStreamController(new LiveStreamService(web.client, "http://media:8888", "http://media:8889"), liveRoomService, accessService);
        client = ControllerTestClient.of(controller, TestUsers.MEMBER);
    }

    @Test
    @DisplayName("沒有訂閱時回 403，不向直播伺服器取資料")
    void live_notSubscribed_isForbidden() {
        lenient().when(accessService.canWatchLive(any(), any())).thenReturn(Mono.just(false));

        client.get().uri("/live/room001/index.m3u8").exchange().expectStatus().isForbidden();
        client.get().uri("/live/room001/seg1.ts").exchange().expectStatus().isForbidden();
        assertThat(web.requests).isEmpty();
    }

    @Test
    @DisplayName("沒有這個直播間時回 404")
    void live_unknownRoom_isNotFound() {
        client.get().uri("/live/unknown/index.m3u8").exchange().expectStatus().isNotFound();
        assertThat(web.requests).isEmpty();
    }

    @Test
    @DisplayName("已訂閱時轉送播放清單")
    void getPlaylist_subscribed_isProxied() {
        client.get().uri("/live/room001/index.m3u8").exchange().expectStatus().isOk()
                .expectHeader().contentType("application/vnd.apple.mpegurl").expectBody(String.class).isEqualTo("data");
        assertThat(web.requests.getFirst().url()).hasToString("http://media:8888/room001/index.m3u8?cookieCheck=1");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({ "seg1.ts, video/mp2t", "low.m3u8, application/vnd.apple.mpegurl", "init.mp4, video/mp4", "other.bin, application/octet-stream" })
    @DisplayName("片段依副檔名回傳格式，並帶上連線代號")
    void getSegment_hasContentType(String filename, String contentType) {
        client.get().uri("/live/room001/" + filename + "?session=abc-1").exchange().expectStatus().isOk().expectHeader().contentType(contentType);
        assertThat(web.requests.getFirst().url()).hasParameter("session", "abc-1");
    }

    @Test
    @DisplayName("只轉送播放器需要的參數")
    void getSegment_forwardsPlayerParamsOnly() {
        client.get().uri("/live/room001/video.m3u8?session=abc&_HLS_msn=8&_HLS_part=7&other=x").exchange().expectStatus().isOk();
        assertThat(web.requests.getFirst().url()).hasToString("http://media:8888/room001/video.m3u8?_HLS_msn=8&_HLS_part=7&session=abc");
    }

    @ParameterizedTest
    @ValueSource(strings = { "a b.ts", "a;b.ts", "影片.ts" })
    @DisplayName("檔名或連線代號不正確時回 400")
    void getSegment_invalidName_isBadRequest(String filename) {
        client.get().uri("/live/room001/{file}", filename).exchange().expectStatus().isBadRequest();
        client.get().uri("/live/room001/seg1.ts?session={s}", "a&b").exchange().expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("還沒有推流時回 404，直播伺服器沒有啟動時回 503")
    void live_notStreaming_returnsStatus() {
        mediaServer = HttpStatus.NOT_FOUND;
        client.get().uri("/live/room001/index.m3u8").exchange().expectStatus().isNotFound();

        mediaServerDown = true;
        client.get().uri("/live/room001/index.m3u8").exchange().expectStatus().isEqualTo(503);
    }
}
