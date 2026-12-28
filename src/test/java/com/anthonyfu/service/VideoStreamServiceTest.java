package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.util.NoSuchElementException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpResponse;
import org.springframework.web.reactive.function.client.ClientResponse;

import com.anthonyfu.support.StubWebClient;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("VideoStreamService：影片串流")
class VideoStreamServiceTest {

    private final VideoStorageService storage = mock(VideoStorageService.class);
    private final ByteArrayResource video = new ByteArrayResource("0123456789".getBytes());
    private StubWebClient remote;
    private VideoStreamService videoStreamService;

    @BeforeEach
    void setUp() {
        lenient().when(storage.resolve(anyString())).thenReturn(Mono.empty());
        lenient().when(storage.resolve("a.mp4")).thenReturn(Mono.just(video));
        remote = new StubWebClient(request -> ClientResponse.create(HttpStatus.PARTIAL_CONTENT)
                .header("Content-Range", "bytes 0-3/10").header("Content-Length", "4").body("0123").build());
        videoStreamService = new VideoStreamService(storage, remote.client);
    }

    @Test
    @DisplayName("沒有 Range 時回傳整份檔案")
    void streamLocal_withoutRange_returnsWholeFile() {
        StepVerifier.create(videoStreamService.streamLocal("a.mp4", null)).assertNext(response -> {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isSameAs(video);
        }).verifyComplete();
    }

    @Test
    @DisplayName("有 Range 時只回傳指定的部分")
    void streamLocal_withRange_returnsPart() {
        StepVerifier.create(videoStreamService.streamLocal("a.mp4", "bytes=2-5")).assertNext(response -> {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PARTIAL_CONTENT);
            assertThat(response.getHeaders().getFirst("Content-Range")).isEqualTo("bytes 2-5/10");
            assertThat(response.getHeaders().getContentLength()).isEqualTo(4);
            assertThat((byte[]) response.getBody()).isEqualTo("2345".getBytes());
        }).verifyComplete();
    }

    @Test
    @DisplayName("影片不存在")
    void streamLocal_missing_throwsNotFound() {
        StepVerifier.create(videoStreamService.streamLocal("missing.mp4", null)).verifyError(NoSuchElementException.class);
    }

    @Test
    @DisplayName("遠端影片：轉送 Range 與回應標頭")
    void streamRemote_forwardsRangeAndHeaders() {
        MockServerHttpResponse response = new MockServerHttpResponse();

        videoStreamService.streamRemote("https://example.com/v.webm", "bytes=0-3", response).block();

        assertThat(remote.requests.getFirst().headers().getFirst("Range")).isEqualTo("bytes=0-3");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PARTIAL_CONTENT);
        assertThat(response.getHeaders().getFirst("Content-Range")).isEqualTo("bytes 0-3/10");
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.parseMediaType("video/webm"));
        StepVerifier.create(response.getBodyAsString()).expectNext("0123").verifyComplete();
    }

    @Test
    @DisplayName("遠端影片：沒有 Range 時不加標頭")
    void streamRemote_withoutRange_sendsNoHeader() {
        videoStreamService.streamRemote("https://example.com/v.mp4", null, new MockServerHttpResponse()).block();

        assertThat(remote.requests.getFirst().headers().containsHeader("Range")).isFalse();
    }
}
