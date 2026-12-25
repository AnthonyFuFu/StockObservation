package com.anthonyfu.service;

import java.net.URI;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 直播 HLS 串流服務
 *
 * 代理 MediaMTX 的 HLS 串流給前端瀏覽器。
 * MediaMTX 負責 RTMP → HLS 轉碼，本服務只負責轉發。
 *
 * 流程：
 * OBS → RTMP → MediaMTX(:1935) → HLS(:8888) → 本服務代理 → 瀏覽器
 */
@Service
public class LiveStreamService {

    private final WebClient webClient;

    /** MediaMTX 的 HLS 位址 */
    private final String mediaMtxHlsBase;

    public LiveStreamService(WebClient webClient, @Value("${app.mediamtx.hls-url:http://localhost:8888}") String mediaMtxHlsBase) {
        this.webClient = webClient;
        this.mediaMtxHlsBase = mediaMtxHlsBase;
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
    public Mono<Void> proxySegment(String roomId, String filename, String session, ServerHttpResponse response) {
        URI url = mediaMtx(roomId, filename).queryParamIfPresent("session", Optional.ofNullable(session)).build().encode().toUri();
        String contentType = filename.endsWith(".ts") ? "video/mp2t"
                : filename.endsWith(".m3u8") ? "application/vnd.apple.mpegurl"
                : filename.endsWith(".mp4") ? "video/mp4"
                : "application/octet-stream";
        return proxyMediaMtx(url, contentType, response);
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
