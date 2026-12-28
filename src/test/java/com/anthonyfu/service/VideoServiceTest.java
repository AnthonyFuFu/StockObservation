package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

import com.anthonyfu.model.entity.Video;
import com.anthonyfu.repository.VideoRepository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@DisplayName("VideoService：影片清單")
class VideoServiceTest {

    @Mock
    private VideoRepository videoRepository;
    @Mock
    private VideoStorageService videoStorageService;

    @InjectMocks
    private VideoService videoService;

    @Test
    @DisplayName("附上播放連結與實際檔案大小")
    void getVideo_existingFile_hasUrlAndSize() {
        Resource file = new ByteArrayResource(new byte[10]);
        when(videoRepository.findByFilename("a.mp4")).thenReturn(Mono.just(Video.builder().filename("a.mp4").title("入門")
                .tags(new String[] { "K線" }).releaseDate(LocalDate.of(2026, 1, 2)).build()));
        when(videoStorageService.resolve("a.mp4")).thenReturn(Mono.just(file));
        when(videoStorageService.sizeOf(file)).thenReturn(10L);

        StepVerifier.create(videoService.getVideo("a.mp4")).assertNext(info -> {
            assertThat(info.getVideoUrl()).isEqualTo("/api/video/local/a.mp4");
            assertThat(info.getSizeBytes()).isEqualTo(10);
            assertThat(info.getTags()).containsExactly("K線");
            assertThat(info.getReleaseDate()).isEqualTo("2026-01-02");
        }).verifyComplete();
    }

    @Test
    @DisplayName("檔案不存在或沒有標籤時仍列出資料，大小為 0")
    void listVideos_missingFile_isStillListed() {
        when(videoRepository.findAllByOrderByCategoryAscTitleAsc()).thenReturn(Flux.just(Video.builder().filename("gone.mp4").build()));
        when(videoStorageService.resolve("gone.mp4")).thenReturn(Mono.empty());

        StepVerifier.create(videoService.listVideos()).assertNext(info -> {
            assertThat(info.getSizeBytes()).isZero();
            assertThat(info.getTags()).isEmpty();
            assertThat(info.getReleaseDate()).isNull();
        }).verifyComplete();
    }
}
