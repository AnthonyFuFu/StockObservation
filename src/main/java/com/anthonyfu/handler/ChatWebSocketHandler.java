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
import org.springframework.web.util.UriComponentsBuilder;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.BufferOverflowStrategy;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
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

    /** 有人在線上的聊天室；最後一位離開時移除 */
    private final Map<String, ChatRoom> rooms = new ConcurrentHashMap<>();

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
                .filterWhen(user -> liveRoomService.findRoom(roomId).flatMap(room -> accessService.canWatchLive(user, room))
                        .defaultIfEmpty(false))
                .map(LoginUser::displayName)
                .defaultIfEmpty("")
                .flatMap(name -> name.isEmpty() ? session.close(CloseStatus.POLICY_VIOLATION) : join(session, roomId, name));
    }

    private Mono<Void> join(WebSocketSession session, String roomId, String name) {
        ChatRoom room = enter(roomId);
        Mono<Void> input = session.receive()
                .map(WebSocketMessage::getPayloadAsText)
                .doOnNext(text -> room.broadcast(formatMessage(name, text)))
                .then();
        Mono<Void> output = session.send(room.messages().map(session::textMessage));
        // 任一方向結束就離開房間
        return Mono.firstWithSignal(input, output).doFinally(signal -> leave(roomId));
    }

    public int getViewerCount(String roomId) {
        ChatRoom room = rooms.get(roomId);
        return room == null ? 0 : room.viewers;
    }

    // 進出都在 compute 內完成，同時有人進來又有人離開時，人數與頻道才不會錯亂
    private ChatRoom enter(String roomId) {
        return rooms.compute(roomId, (id, existing) -> {
            ChatRoom room = existing == null ? new ChatRoom() : existing;
            room.viewers++;
            return room;
        });
    }

    private void leave(String roomId) {
        rooms.computeIfPresent(roomId, (id, room) -> --room.viewers == 0 ? null : room);
    }

    private static String extractRoomId(WebSocketSession session) {
        String roomId = UriComponentsBuilder.fromUri(session.getHandshakeInfo().getUri()).build().getQueryParams().getFirst("roomId");
        return roomId == null ? "" : roomId;
    }

    /** 一個直播間的廣播頻道與線上人數 */
    private static final class ChatRoom {

        private static final int BUFFER = 256;

        private final Sinks.Many<String> sink = Sinks.many().multicast().onBackpressureBuffer(BUFFER, false);
        private volatile int viewers;

        /** 同一時間只能有一個人寫入，否則同時送出的訊息會遺失 */
        synchronized void broadcast(String message) {
            sink.tryEmitNext(message);
        }

        /** 網路較慢的觀眾只會漏掉自己的舊訊息，不影響其他人 */
        Flux<String> messages() {
            return sink.asFlux().onBackpressureBuffer(BUFFER, BufferOverflowStrategy.DROP_OLDEST);
        }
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
