package com.anthonyfu.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.VideoStreamService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

@RestController
@RequiredArgsConstructor
@RequestMapping("/video")
public class VideoStreamController {

	private final VideoStreamService videoStreamService;

	private final AccessService accessService;

	/** 串流本地影片（支援 Range / 拖曳進度條）；付費課程的影片要購買後才能觀看 */
	@GetMapping("/local/{filename}")
	public Mono<ResponseEntity<Object>> streamLocal(
			@PathVariable String filename,
			@AuthenticationPrincipal LoginUser user,
			@RequestHeader(value = "Range", required = false) String rangeHeader) {
		return accessService.canWatchVideo(user, filename)
				.flatMap(allowed -> allowed ? videoStreamService.streamLocal(filename, rangeHeader)
						: Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "購買課程後才能觀看這部影片")));
	}

	/** 串流遠端影片（代理轉發），限管理員 */
	@GetMapping("/remote")
	public Mono<Void> streamRemote(@RequestParam String url, @RequestHeader(value = "Range", required = false) String rangeHeader, ServerHttpResponse response) {
		return videoStreamService.streamRemote(url, rangeHeader, response);
	}
}
