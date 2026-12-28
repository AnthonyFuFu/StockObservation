package com.anthonyfu.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("MediaTypeResolver：影片格式")
class MediaTypeResolverTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({ "a.mp4, video/mp4", "A.WEBM, video/webm", "https://example.com/v.mov?token=a.b, video/quicktime", "unknown.xyz, video/mp4", "noext, video/mp4" })
    @DisplayName("依副檔名判斷，無法判斷時預設為 mp4")
    void resolve_byExtension(String filename, String expected) {
        assertThat(MediaTypeResolver.resolve(filename)).hasToString(expected);
    }
}
