package com.anthonyfu.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Publisher;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.socket.CloseStatus;
import org.springframework.web.reactive.socket.HandshakeInfo;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;

import com.anthonyfu.security.LoginUser;
import com.anthonyfu.security.ReloadingSecurityContextRepository;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("ChatWebSocketHandler：直播聊天室")
class ChatWebSocketHandlerTest {

    private final LiveRoomService liveRoomService = new LiveRoomService(event -> { });
    private final AccessService accessService = mock(AccessService.class);
    private final ChatWebSocketHandler handler = new ChatWebSocketHandler(JsonMapper.builder().build(), liveRoomService, accessService);

    /** 一位觀眾的連線：incoming 是他送出的訊息，received 是他收到的訊息 */
    private static final class Viewer {
        final Sinks.Many<WebSocketMessage> incoming = Sinks.many().unicast().onBackpressureBuffer();
        final List<String> received = new CopyOnWriteArrayList<>();
        final WebSocketSession session = mock(WebSocketSession.class);

        Viewer(LoginUser user, String roomId) {
            var principal = ReloadingSecurityContextRepository.contextOf(user).getAuthentication();
            when(session.getHandshakeInfo()).thenReturn(new HandshakeInfo(URI.create("ws://localhost/api/ws/chat?roomId=" + roomId),
                    new HttpHeaders(), Mono.just(principal), null));
            when(session.receive()).thenReturn(incoming.asFlux());
            when(session.textMessage(any())).thenAnswer(call -> message(call.getArgument(0)));
            when(session.send(any())).thenAnswer(call -> Flux.from(call.<Publisher<WebSocketMessage>>getArgument(0))
                    .doOnNext(m -> received.add(m.getPayloadAsText())).then());
            when(session.close(any(CloseStatus.class))).thenReturn(Mono.empty());
        }

        void say(String text) {
            incoming.tryEmitNext(message(text));
        }

        private static WebSocketMessage message(String text) {
            return new WebSocketMessage(WebSocketMessage.Type.TEXT, DefaultDataBufferFactory.sharedInstance.wrap(text.getBytes()));
        }
    }

    @BeforeEach
    void setUp() {
        liveRoomService.createRoom("room001", "直播", "林老師", 9L, 2L, false).block();
        when(accessService.canWatchLive(any(), any())).thenReturn(Mono.just(true));
    }

    private Viewer join(LoginUser user, String roomId) {
        Viewer viewer = new Viewer(user, roomId);
        handler.handle(viewer.session).subscribe();
        return viewer;
    }

    @Test
    @DisplayName("訊息會送給同一個房間的所有人，名稱使用登入帳號")
    void message_isBroadcast() {
        Viewer member = join(TestUsers.MEMBER, "room001"), mentor = join(TestUsers.MENTOR, "room001");

        member.say(" 請問老師 ");

        assertThat(member.received).hasSize(1).isEqualTo(mentor.received);
        assertThat(mentor.received.getFirst()).contains("\"user\":\"一般會員\"", "\"message\":\"請問老師\"");
    }

    @Test
    @DisplayName("人數隨進出更新，全部離開後歸零，之後仍可以重新進入")
    void viewerCount_followsSessions() {
        Viewer first = join(TestUsers.MEMBER, "room001"), second = join(TestUsers.MENTOR, "room001");
        assertThat(handler.getViewerCount("room001")).isEqualTo(2);

        first.incoming.tryEmitComplete();
        assertThat(handler.getViewerCount("room001")).isEqualTo(1);
        second.incoming.tryEmitComplete();
        assertThat(handler.getViewerCount("room001")).isZero();

        Viewer again = join(TestUsers.MEMBER, "room001");
        again.say("回來了");
        assertThat(again.received).hasSize(1);
    }

    @Test
    @DisplayName("沒有訂閱或房間不存在時關閉連線")
    void noAccess_isClosed() {
        verify(join(TestUsers.MEMBER, "unknown").session).close(eq(CloseStatus.POLICY_VIOLATION));

        when(accessService.canWatchLive(any(), any())).thenReturn(Mono.just(false));
        verify(join(TestUsers.MEMBER, "room001").session).close(eq(CloseStatus.POLICY_VIOLATION));
        assertThat(handler.getViewerCount("room001")).isZero();
    }
}
