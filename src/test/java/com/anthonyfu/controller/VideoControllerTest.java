package com.anthonyfu.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import com.anthonyfu.model.VideoInfo;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.VideoService;
import com.anthonyfu.service.VideoStreamService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("VideoController、VideoStreamController：影片與觀看權限")
class VideoControllerTest {

    @Mock
    private VideoService videoService;
    @Mock
    private VideoStreamService videoStreamService;
    @Mock
    private AccessService accessService;

    private VideoController videoController;
    private VideoStreamController streamController;

    @BeforeEach
    void setUp() {
        videoController = new VideoController(videoService, accessService);
        streamController = new VideoStreamController(videoStreamService, accessService);
        lenient().when(accessService.canWatchVideo(any(), eq("free.mp4"))).thenReturn(Mono.just(true));
        lenient().when(accessService.canWatchVideo(isNull(), eq("paid.mp4"))).thenReturn(Mono.just(false));
    }

    private static VideoInfo video(String filename) {
        VideoInfo info = new VideoInfo();
        info.setFilename(filename);
        return info;
    }

    @Test
    @DisplayName("清單不包含沒有購買的課程影片")
    void list_excludesLockedVideos() {
        when(videoService.listVideos()).thenReturn(Flux.just(video("free.mp4"), video("paid.mp4")));

        ControllerTestClient.of(videoController, null).get().uri("/video/list").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(1).jsonPath("$[0].filename").isEqualTo("free.mp4");
    }

    @Test
    @DisplayName("沒有權限的影片資訊視為不存在")
    void info_lockedVideo_returnsNotFound() {
        when(videoService.getVideo(anyString())).thenAnswer(call -> Mono.just(video(call.getArgument(0))));
        var client = ControllerTestClient.of(videoController, null);

        client.get().uri("/video/info/free.mp4").exchange().expectStatus().isOk();
        client.get().uri("/video/info/paid.mp4").exchange().expectStatus().isNotFound();
    }

    @Test
    @DisplayName("串流：沒有權限時回 403，而且不讀取檔案")
    void streamLocal_lockedVideo_returnsForbidden() {
        ControllerTestClient.of(streamController, null).get().uri("/video/local/paid.mp4").exchange()
                .expectStatus().isForbidden().expectBody().jsonPath("$.message").isEqualTo("購買課程後才能觀看這部影片");
        verifyNoInteractions(videoStreamService);
    }

    @Test
    @DisplayName("串流：可以觀看時轉交 Range")
    void streamLocal_allowed_passesRange() {
        when(videoStreamService.streamLocal("free.mp4", "bytes=0-3")).thenReturn(Mono.just(ResponseEntity.status(206).body("0123".getBytes())));

        ControllerTestClient.of(streamController, TestUsers.MEMBER).get().uri("/video/local/free.mp4").header("Range", "bytes=0-3").exchange()
                .expectStatus().isEqualTo(206).expectBody(byte[].class).isEqualTo("0123".getBytes());
    }

    @Test
    @DisplayName("串流遠端影片")
    void streamRemote_delegates() {
        when(videoStreamService.streamRemote(eq("https://example.com/v.mp4"), isNull(), any())).thenReturn(Mono.empty());

        ControllerTestClient.of(streamController, TestUsers.ADMIN).get().uri("/video/remote?url=https://example.com/v.mp4").exchange().expectStatus().isOk();
    }
}
