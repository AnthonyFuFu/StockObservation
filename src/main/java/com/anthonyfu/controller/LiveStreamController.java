package com.anthonyfu.controller;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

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

	/** 播放器會帶的參數：觀眾連線代號，以及低延遲播放時指定要等哪一段 */
	private static final Set<String> PLAYER_PARAMS = Set.of("session", "_HLS_msn", "_HLS_part", "_HLS_skip");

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
	public Mono<Void> getSegment(@PathVariable String roomId, @PathVariable String filename, @RequestParam Map<String, String> query,
			@AuthenticationPrincipal LoginUser user, ServerHttpResponse response) {
		if (!filename.matches("[A-Za-z0-9._-]+")) throw new IllegalArgumentException("檔名格式不正確");
		Map<String, String> params = new TreeMap<>(query);
		params.keySet().retainAll(PLAYER_PARAMS);
		if (!params.values().stream().allMatch(value -> value.matches("[A-Za-z0-9-]+"))) throw new IllegalArgumentException("播放參數格式不正確");
		return requireAccess(roomId, user).then(Mono.defer(() -> liveStreamService.proxySegment(roomId, filename, params, response)));
	}

	/** 只有訂閱者、開台者與管理員可以取得畫面；房間不存在時回 404 */
	private Mono<Void> requireAccess(String roomId, LoginUser user) {
		return liveRoomService.getRoom(roomId).flatMap(room -> accessService.canWatchLive(user, room))
				.flatMap(allowed -> allowed ? Mono.empty()
						: Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "訂閱這位專家後才能觀看直播")));
	}
}
