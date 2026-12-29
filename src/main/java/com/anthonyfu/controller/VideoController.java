package com.anthonyfu.controller;

import com.anthonyfu.model.VideoInfo;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.VideoService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequiredArgsConstructor
@RequestMapping("/video")
public class VideoController {

	private final VideoService videoService;
	private final AccessService accessService;

	/** 免費影片清單，不含未購買的課程影片，以及專家自己上傳的影片與回放（標題、簡介、分類、播放連結等） */
	@GetMapping("/list")
	public Flux<VideoInfo> list(@AuthenticationPrincipal LoginUser user) {
		return videoService.listVideos().filter(video -> video.getMentorId() == null).filterWhen(video -> accessService.canWatchVideo(user, video.getFilename()));
	}

	/** 取得單一影片的詳細資訊 */
	@GetMapping("/info/{filename}")
	public Mono<ResponseEntity<VideoInfo>> info(@PathVariable String filename, @AuthenticationPrincipal LoginUser user) {
		return videoService.getVideo(filename).filterWhen(video -> accessService.canWatchVideo(user, filename)).map(ResponseEntity::ok).defaultIfEmpty(ResponseEntity.notFound().build());
	}
}
