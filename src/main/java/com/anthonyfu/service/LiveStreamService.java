package com.anthonyfu.service;

import java.net.URI;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 直播串流服務：瀏覽器不直接連 MediaMTX，推流與觀看都由這裡轉送，才能沿用網站的 https 與登入身分。
 *
 * 推流：瀏覽器 → WHIP → 本服務 → MediaMTX(:8889)；影像本身以 WebRTC 直接傳到 MediaMTX
 * 觀看：MediaMTX HLS(:8888) → 本服務 → 瀏覽器
 */
@Service
public class LiveStreamService {

    private final WebClient webClient;

    /** MediaMTX 的 HLS 位址 */
    private final String mediaMtxHlsBase;

    /** MediaMTX 的 WebRTC（WHIP）位址 */
    private final String mediaMtxWebrtcBase;

    public LiveStreamService(WebClient webClient, @Value("${app.mediamtx.hls-url:http://localhost:8888}") String mediaMtxHlsBase,
            @Value("${app.mediamtx.webrtc-url:http://localhost:8889}") String mediaMtxWebrtcBase) {
        this.webClient = webClient;
        this.mediaMtxHlsBase = mediaMtxHlsBase;
        this.mediaMtxWebrtcBase = mediaMtxWebrtcBase;
    }

    /**
     * 代理 HLS 播放清單（.m3u8）
     */
    public Mono<Void> proxyPlaylist(String roomId, ServerHttpResponse response) {
        // 帶上 cookieCheck，MediaMTX 才會改用網址中的 session 辨識觀眾，而不是要求瀏覽器存 Cookie
        URI url = mediaMtx(roomId, "index.m3u8").queryParam("cookieCheck", "1").build().encode().toUri();
        return proxyMediaMtx(url, "application/vnd.apple.mpegurl", response);
    }

    /**
     * 代理 HLS 影片片段（.ts）或 HLS 子清單
     */
    public Mono<Void> proxySegment(String roomId, String filename, Map<String, String> params, ServerHttpResponse response) {
        UriComponentsBuilder builder = mediaMtx(roomId, filename);
        params.forEach((name, value) -> builder.queryParam(name, value));
        URI url = builder.build().encode().toUri();
        String contentType = filename.endsWith(".ts") ? "video/mp2t"
                : filename.endsWith(".m3u8") ? "application/vnd.apple.mpegurl"
                : filename.endsWith(".mp4") ? "video/mp4"
                : "application/octet-stream";
        return proxyMediaMtx(url, contentType, response);
    }

    /** 開始推流：把瀏覽器的 SDP 交給 MediaMTX，Location 改成相對於本站網址的連線位置 */
    public Mono<ResponseEntity<String>> startPublish(String roomId, String sdp) {
        URI url = UriComponentsBuilder.fromUriString(mediaMtxWebrtcBase).pathSegment(roomId, "whip").build().encode().toUri();
        return forwardWhip(HttpMethod.POST, url, "application/sdp", sdp);
    }

    /** 推流中補送連線候選位址（PATCH），或結束推流（DELETE） */
    public Mono<ResponseEntity<String>> updatePublish(HttpMethod method, String roomId, String session, String fragment) {
        URI url = UriComponentsBuilder.fromUriString(mediaMtxWebrtcBase).pathSegment(roomId, "whip", session).build().encode().toUri();
        return forwardWhip(method, url, "application/trickle-ice-sdpfrag", fragment);
    }

    private Mono<ResponseEntity<String>> forwardWhip(HttpMethod method, URI url, String contentType, String body) {
        return webClient.method(method).uri(url)
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.IF_MATCH, "*")
                .bodyValue(body)
                .exchangeToMono(reply -> {
                    HttpHeaders received = reply.headers().asHttpHeaders();
                    var response = ResponseEntity.status(reply.statusCode());
                    if (received.getContentType() != null) response.contentType(received.getContentType());
                    String location = received.getFirst(HttpHeaders.LOCATION);
                    if (location != null) response.header(HttpHeaders.LOCATION, "whip/" + location.substring(location.lastIndexOf('/') + 1));
                    return reply.bodyToMono(String.class).map(response::body).switchIfEmpty(Mono.fromSupplier(response::build));
                })
                .onErrorResume(WebClientRequestException.class, e -> Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()));
    }

    private UriComponentsBuilder mediaMtx(String roomId, String filename) {
        return UriComponentsBuilder.fromUriString(mediaMtxHlsBase).pathSegment(roomId, filename);
    }

    /**
     * 通用代理：從 MediaMTX 取得資料，直接寫入 ServerHttpResponse
     */
    private Mono<Void> proxyMediaMtx(URI url, String contentType, ServerHttpResponse response) {
        return webClient.get()
                .uri(url)
                .exchangeToMono(clientResponse -> {
                    int statusCode = clientResponse.statusCode().value();

                    // MediaMTX 回 404 = 還沒有人推流
                    if (statusCode == 404) {
                        response.setStatusCode(HttpStatus.NOT_FOUND);
                        return response.setComplete();
                    }

                    response.setStatusCode(HttpStatus.valueOf(statusCode));
                    response.getHeaders().set("Content-Type", contentType);
                    response.getHeaders().set("Cache-Control", "no-cache");

                    // 轉發 Content-Length
                    HttpHeaders remoteHeaders = clientResponse.headers().asHttpHeaders();
                    if (remoteHeaders.getContentLength() > 0) {
                        response.getHeaders().setContentLength(remoteHeaders.getContentLength());
                    }

                    Flux<DataBuffer> body = clientResponse.bodyToFlux(DataBuffer.class);
                    return response.writeWith(body);
                })
                // 直播伺服器沒有啟動時，播放器會顯示等待畫面並自動重試
                .onErrorResume(WebClientRequestException.class, e -> {
                    response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
                    return response.setComplete();
                });
    }
}
