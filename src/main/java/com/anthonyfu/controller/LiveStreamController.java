package com.anthonyfu.controller;

import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.LiveStreamService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@RestController
@RequiredArgsConstructor
@RequestMapping("/live")
public class LiveStreamController {

	private final LiveStreamService liveStreamService;
	private final LiveRoomService liveRoomService;
	private final AccessService accessService;
	
	/** 取得 HLS 播放清單 */
	@GetMapping("/{roomId}/index.m3u8")
	public Mono<Void> getPlaylist(@PathVariable String roomId, @AuthenticationPrincipal LoginUser user, ServerHttpResponse response) {
		return requireAccess(roomId, user).then(Mono.defer(() -> liveStreamService.proxyPlaylist(roomId, response)));
	}

	/** 取得 HLS 片段（.ts / .m3u8 / .mp4） */
	@GetMapping("/{roomId}/{filename}")
	public Mono<Void> getSegment(@PathVariable String roomId, @PathVariable String filename, @RequestParam(required = false) String session,
			@AuthenticationPrincipal LoginUser user, ServerHttpResponse response) {
		if (!filename.matches("[A-Za-z0-9._-]+")) throw new IllegalArgumentException("檔名格式不正確");
		if (session != null && !session.matches("[A-Za-z0-9-]+")) throw new IllegalArgumentException("連線代號格式不正確");
		return requireAccess(roomId, user).then(Mono.defer(() -> liveStreamService.proxySegment(roomId, filename, session, response)));
	}

	/** 只有訂閱者、開台者與管理員可以取得畫面；房間不存在時回 404 */
	private Mono<Void> requireAccess(String roomId, LoginUser user) {
		return liveRoomService.getRoom(roomId).flatMap(room -> accessService.canWatchLive(user, room))
				.flatMap(allowed -> allowed ? Mono.empty()
						: Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "訂閱這位專家後才能觀看直播")));
	}
}
