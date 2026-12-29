package com.anthonyfu.service;

import com.anthonyfu.model.VideoInfo;
import com.anthonyfu.model.entity.Video;
import com.anthonyfu.repository.VideoRepository;

import org.springframework.stereotype.Service;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.List;

@Service
public class VideoService {

	private final VideoRepository videoRepository;
	private final VideoStorageService videoStorageService;

	public VideoService(VideoRepository videoRepository, VideoStorageService videoStorageService) {
		this.videoRepository = videoRepository;
		this.videoStorageService = videoStorageService;
	}

	/** 取得所有影片清單（資料來自 DB videos 表，可自由新增/編輯資料列來擴充） */
	public Flux<VideoInfo> listVideos() {
		return videoRepository.findAllByOrderByCategoryAscTitleAsc().flatMapSequential(this::toVideoInfo);
	}

	/** 依檔名取得單一影片詳細資訊 */
	public Mono<VideoInfo> getVideo(String filename) {
		return videoRepository.findByFilename(filename).flatMap(this::toVideoInfo);
	}

	/** 專家可以選用的影片：自己上傳的，加上目前已經在使用的 */
	public Flux<Video> selectable(Long mentorId, String... inUse) {
		return videoRepository.findAllByOrderByCategoryAscTitleAsc()
				.filter(video -> mentorId.equals(video.getMentorId()) || Arrays.asList(inUse).contains(video.getFilename()));
	}

	/** 專家能不能把影片放進自己的內容；放進去會改變影片的觀看權限，因此不能選別人的影片 */
	public Mono<Boolean> canUse(String filename, String inUse, Long mentorId) {
		if (filename == null || filename.isBlank() || filename.equals(inUse)) return Mono.just(true);
		return videoRepository.findByFilename(filename).map(video -> mentorId.equals(video.getMentorId())).defaultIfEmpty(false);
	}

	private Mono<VideoInfo> toVideoInfo(Video video) {
		return resolveSize(video.getFilename()).map(size -> {
			VideoInfo info = new VideoInfo();
			info.setFilename(video.getFilename());
			info.setTitle(video.getTitle());
			info.setDescription(video.getDescription());
			info.setCategory(video.getCategory());
			info.setTags(video.getTags() != null ? Arrays.asList(video.getTags()) : List.of());
			info.setReleaseDate(video.getReleaseDate() != null ? video.getReleaseDate().toString() : null);
			info.setVideoUrl("/api/video/local/" + video.getFilename());
			info.setSizeBytes(size);
			info.setMentorId(video.getMentorId());
			return info;
		});
	}

	/** 查詢實際影片檔案大小，檔案不存在時回傳 0（不影響資料庫資料的顯示）*/
	private Mono<Long> resolveSize(String filename) {
		return videoStorageService.resolve(filename)
				.map(videoStorageService::sizeOf)
				.defaultIfEmpty(0L);
	}
}

