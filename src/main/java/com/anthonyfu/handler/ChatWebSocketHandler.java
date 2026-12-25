package com.anthonyfu.handler;

import tools.jackson.databind.ObjectMapper;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.LiveRoomService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.CloseStatus;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 直播聊天室 WebSocket Handler
 *
 * 每個直播間（roomId）有獨立的訊息廣播頻道。
 * 觀眾連線時自動加入對應房間，斷線時自動離開。
 */
@Component
@RequiredArgsConstructor
public class ChatWebSocketHandler implements WebSocketHandler {

    private final ObjectMapper objectMapper;

    /** 每個直播間的訊息廣播頻道 */
    private final Map<String, Sinks.Many<String>> roomSinks = new ConcurrentHashMap<>();

    /** 每個直播間的線上人數 */
    private final Map<String, Integer> viewerCounts = new ConcurrentHashMap<>();

    private final LiveRoomService liveRoomService;
    private final AccessService accessService;

    /** 進入聊天室的條件與看直播相同；沒有權限時直接關閉連線 */
    @Override
    public Mono<Void> handle(WebSocketSession session) {
        // 從 URL 取得 roomId，例如 ws://localhost:8080/api/ws/chat?roomId=room001
        String roomId = extractRoomId(session);
        return session.getHandshakeInfo().getPrincipal()
                .ofType(Authentication.class)
                .map(authentication -> (LoginUser) authentication.getPrincipal())
                .filterWhen(user -> liveRoomService.getRoom(roomId).flatMap(room -> accessService.canWatchLive(user, room))
                        .onErrorReturn(NoSuchElementException.class, false))
                .map(LoginUser::displayName)
                .defaultIfEmpty("")
                .flatMap(name -> name.isEmpty() ? session.close(CloseStatus.POLICY_VIOLATION) : join(session, roomId, name));
    }

    private Mono<Void> join(WebSocketSession session, String roomId, String name) {
        // 取得或建立該房間的廣播頻道
        Sinks.Many<String> sink = roomSinks.computeIfAbsent(roomId,
                k -> Sinks.many().multicast().onBackpressureBuffer(256, false));

        // 觀眾人數 +1
        viewerCounts.merge(roomId, 1, Integer::sum);

        // 接收觀眾發送的訊息 → 廣播給該房間所有人
        Mono<Void> input = session.receive()
                .map(WebSocketMessage::getPayloadAsText)
                .doOnNext(msg -> sink.tryEmitNext(formatMessage(name, msg)))
                .then();

        // 將房間的廣播訊息推送給這位觀眾；任一方向結束就離開房間
        Mono<Void> output = session.send(sink.asFlux().map(session::textMessage));
        return Mono.firstWithSignal(input, output).doFinally(signal -> {
            // 觀眾離線，人數 -1
            if (viewerCounts.merge(roomId, -1, Integer::sum) <= 0) {
                viewerCounts.remove(roomId);
                roomSinks.remove(roomId);
            }
        });
    }

    public int getViewerCount(String roomId) {
        return viewerCounts.getOrDefault(roomId, 0);
    }

    private String extractRoomId(WebSocketSession session) {
        String query = session.getHandshakeInfo().getUri().getQuery();
        if (query != null && query.contains("roomId=")) {
            String[] parts = query.split("roomId=");
            return parts.length > 1 ? parts[1].split("&")[0] : "default";
        }
        return "default";
    }

    /** 名稱使用登入的帳號，不採用前端送來的值 */
    private String formatMessage(String name, String rawMessage) {
        String text = rawMessage.strip();
        return objectMapper.writeValueAsString(Map.of(
                "user", name,
                "message", text.length() > 300 ? text.substring(0, 300) : text,
                "time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))));
    }
}
