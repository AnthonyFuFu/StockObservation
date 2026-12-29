package com.anthonyfu.controller;

import com.anthonyfu.handler.ChatWebSocketHandler;
import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.repository.MentorRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.LiveRoomService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequiredArgsConstructor
@RequestMapping("/rooms")
public class LiveRoomController {

	private final LiveRoomService liveRoomService;
	private final ChatWebSocketHandler chatHandler;
	private final MentorRepository mentorRepository;
	private final AccessService accessService;

	/** 建立直播間；直播主名稱取自專家資料，沒有連結專家的管理員不能保留回放 */
	@PostMapping
	public Mono<LiveRoom> createRoom(@RequestParam String roomId, @RequestParam String title,
			@RequestParam(defaultValue = "false") boolean keepReplay, @AuthenticationPrincipal LoginUser user) {
		if (!roomId.matches(LiveRoom.ID_PATTERN)) throw new IllegalArgumentException("房間 ID 請用 3 到 40 個英文、數字、- 或 _");
		if (title.isBlank() || title.length() > 100) throw new IllegalArgumentException("請填寫 100 個字以內的直播標題");
		return mentorRepository.findByUserId(user.id())
				.flatMap(mentor -> liveRoomService.createRoom(roomId, title.trim(), mentor.getName(), user.id(), mentor.getId(), keepReplay))
				.switchIfEmpty(Mono.defer(() -> user.isAdmin()
						? liveRoomService.createRoom(roomId, title.trim(), user.displayName(), user.id(), null, false)
						: Mono.error(new IllegalArgumentException("這個帳號還沒有連結專家資料，請聯絡管理員"))));
	}

	/** 取得所有上線中的直播間 */
	@GetMapping
	public Flux<LiveRoom> listRooms() {
		return liveRoomService.getLiveRooms().map(room -> room.withViewerCount(chatHandler.getViewerCount(room.roomId())));
	}

	/** 取得特定直播間資訊 */
	@GetMapping("/{roomId}")
	public Mono<LiveRoom> getRoom(@PathVariable String roomId) {
		return liveRoomService.getRoom(roomId).map(room -> room.withViewerCount(chatHandler.getViewerCount(roomId)));
	}

	/** 目前登入者能不能觀看；沒登入時 signedIn 為 false */
	@GetMapping("/{roomId}/access")
	public Mono<Access> access(@PathVariable String roomId, @AuthenticationPrincipal LoginUser user) {
		return liveRoomService.getRoom(roomId).flatMap(room -> user == null ? Mono.just(new Access(false, false))
				: accessService.canWatchLive(user, room).map(allowed -> new Access(true, allowed)));
	}

	public record Access(boolean signedIn, boolean allowed) {
	}

	/** 關閉直播間，限開台者本人或管理員 */
	@DeleteMapping("/{roomId}")
	public Mono<Void> closeRoom(@PathVariable String roomId, @AuthenticationPrincipal LoginUser user) {
		return liveRoomService.getRoom(roomId)
				.filter(room -> user.isAdmin() || user.id().equals(room.ownerId()))
				.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "只有開台者可以結束直播")))
				.flatMap(room -> liveRoomService.closeRoom(roomId));
	}
}
