package com.anthonyfu.controller;

import com.anthonyfu.model.VideoInfo;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.MentorScopeService;
import com.anthonyfu.service.VideoUploadService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;

@RestController
@RequiredArgsConstructor
@RequestMapping("/video/admin")
public class VideoAdminController {

	private final VideoUploadService videoUploadService;
	private final MentorScopeService mentorScope;
	
	/** 後台影片管理：上傳影片檔案並同時寫入 videos 資料表；專家上傳的影片歸屬於自己 */
	@PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public Mono<VideoInfo> upload(
			@RequestPart("file") FilePart file,
			@RequestPart(value = "title", required = false) String title,
			@RequestPart(value = "description", required = false) String description,
			@RequestPart(value = "category", required = false) String category,
			@RequestPart(value = "tags", required = false) String tags,
			@RequestPart(value = "releaseDate", required = false) String releaseDate,
			@AuthenticationPrincipal LoginUser user) {
		if (user.isAdmin()) return videoUploadService.upload(file, title, description, category, tags, releaseDate, null);
		return mentorScope.ownMentor(user)
				.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "這個帳號還沒有連結專家資料，請聯絡管理員")))
				.flatMap(mentor -> videoUploadService.upload(file, title, description, category, tags, releaseDate, mentor.getId()));
	}

	@DeleteMapping("/{filename}")
	public Mono<Void> delete(@PathVariable String filename) {
		return videoUploadService.delete(filename);
	}
}
