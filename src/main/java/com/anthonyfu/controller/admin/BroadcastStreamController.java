package com.anthonyfu.controller.admin;

import java.util.NoSuchElementException;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.LiveStreamService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 瀏覽器推流（WHIP），限專家與管理員 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/broadcast/{roomId}/whip")
public class BroadcastStreamController {

    private final LiveStreamService liveStreamService;
    private final LiveRoomService liveRoomService;

    /** 開始推流；直播中的房間只有原本的開台者可以重新連線 */
    @PostMapping
    public Mono<ResponseEntity<String>> start(@PathVariable String roomId, @RequestBody String sdp, @AuthenticationPrincipal LoginUser user) {
        requireValid(roomId, "[A-Za-z0-9_-]{3,40}");
        return liveRoomService.getRoom(roomId).map(room -> room.ownerId().equals(user.id()))
                .onErrorReturn(NoSuchElementException.class, true) // 推流成功後才會建立房間
                .flatMap(allowed -> allowed ? liveStreamService.startPublish(roomId, sdp)
                        : Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "這個房間正在直播")));
    }

    @PatchMapping("/{session}")
    public Mono<ResponseEntity<String>> addCandidates(@PathVariable String roomId, @PathVariable String session, @RequestBody String fragment) {
        return update(HttpMethod.PATCH, roomId, session, fragment);
    }

    @DeleteMapping("/{session}")
    public Mono<ResponseEntity<String>> stop(@PathVariable String roomId, @PathVariable String session) {
        return update(HttpMethod.DELETE, roomId, session, "");
    }

    /** session 是 MediaMTX 產生的隨機代號，只有推流的瀏覽器知道 */
    private Mono<ResponseEntity<String>> update(HttpMethod method, String roomId, String session, String body) {
        requireValid(roomId, "[A-Za-z0-9_-]{3,40}");
        requireValid(session, "[A-Za-z0-9-]+");
        return liveStreamService.updatePublish(method, roomId, session, body);
    }

    private static void requireValid(String value, String pattern) {
        if (!value.matches(pattern)) throw new IllegalArgumentException("直播代號格式不正確");
    }
}
