package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.codec.multipart.FilePart;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("VideoStorageService：影片檔案")
class VideoStorageServiceTest {

    @TempDir
    private Path root;

    private Path uploadDir;
    private VideoStorageService storage;

    @BeforeEach
    void setUp() {
        uploadDir = root.resolve("videos");
        storage = new VideoStorageService(new PathMatchingResourcePatternResolver(), uploadDir.toString());
    }

    @Test
    @DisplayName("上傳、讀取與刪除")
    void saveResolveDelete_roundTrip() {
        FilePart file = mock(FilePart.class);
        when(file.transferTo(any(Path.class))).thenAnswer(call -> Mono.fromCallable(() -> Files.writeString(call.getArgument(0), "video")).then());

        storage.save(file, "new.mp4").block();

        StepVerifier.create(storage.resolve("new.mp4").map(storage::sizeOf)).expectNext(5L).verifyComplete();
        storage.delete("new.mp4").block();
        assertThat(uploadDir.resolve("new.mp4")).doesNotExist();
    }

    @Test
    @DisplayName("找不到檔案時為空")
    void resolve_missing_isEmpty() {
        StepVerifier.create(storage.resolve("missing.mp4")).verifyComplete();
    }

    @ParameterizedTest
    @ValueSource(strings = { "../secret.txt", "../../etc/passwd", "a/../../secret.txt" })
    @DisplayName("不能讀取或刪除資料夾以外的檔案")
    void pathTraversal_isRejected(String filename) throws IOException {
        Path secret = Files.writeString(root.resolve("secret.txt"), "secret");

        StepVerifier.create(storage.resolve(filename)).verifyError(SecurityException.class);
        StepVerifier.create(storage.delete(filename)).verifyError(SecurityException.class);
        assertThat(secret).exists();
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(nullValues = "null", value = { "../../a b.mp4, a_b.mp4", "影片.mp4, __.mp4", "ok-1_2.mp4, ok-1_2.mp4", "null, ''" })
    @DisplayName("檔名只保留安全的字元")
    void sanitizeFilename_removesUnsafeCharacters(String raw, String expected) {
        assertThat(storage.sanitizeFilename(raw)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({ "a.mp4, true", "a.MKV, true", "a.exe, false", "mp4, false", ".mp4, false", "a.mp4.sh, false" })
    @DisplayName("只接受影片格式")
    void isAllowedExtension_onlyVideos(String filename, boolean expected) {
        assertThat(storage.isAllowedExtension(filename)).isEqualTo(expected);
    }

    @Test
    @DisplayName("讀不到大小時視為 0")
    void sizeOf_unreadable_isZero() throws IOException {
        Resource broken = mock(Resource.class);
        when(broken.contentLength()).thenThrow(new IOException("broken"));

        assertThat(storage.sizeOf(broken)).isZero();
    }
}
