package com.anthonyfu.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;

@DisplayName("RangeRequest：影片分段請求")
class RangeRequestTest {

    private static final long MB = 1024 * 1024;

    @ParameterizedTest(name = "{0}（檔案 {1} 位元組）→ {2}-{3}")
    @CsvSource({ "bytes=0-99, 1000, 0, 99", "bytes=500-, 1000, 500, 999", "bytes=0-5000, 1000, 0, 999", "bytes=999-, 1000, 999, 999", "bytes=-300, 1000, 700, 999", "bytes=-5000, 1000, 0, 999" })
    @DisplayName("解析起訖位置，結尾不超過檔案長度")
    void of_validRange_isParsed(String header, long size, long start, long end) {
        RangeRequest range = RangeRequest.of(header, size);

        assertThat(range.start()).isEqualTo(start);
        assertThat(range.end()).isEqualTo(end);
        assertThat(range.contentLength()).isEqualTo(end - start + 1);
        assertThat(range.status()).isEqualTo(HttpStatus.PARTIAL_CONTENT);
    }

    @Test
    @DisplayName("一次最多回傳 1MB")
    void of_largeRange_isLimitedToOneChunk() {
        assertThat(RangeRequest.of("bytes=0-", 10 * MB).contentLength()).isEqualTo(MB);
        assertThat(RangeRequest.of("bytes=0-" + 5 * MB, 10 * MB).contentLength()).isEqualTo(MB);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = { "null", "items=0-1" })
    @DisplayName("沒有 Range 時代表整份檔案")
    void of_noRange_returnsWholeFile(String header) {
        RangeRequest range = RangeRequest.of(header, 1000);

        assertThat(range).isEqualTo(new RangeRequest(0, 999, 1000, false));
        assertThat(range.status()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("起點超出檔案長度時拒絕")
    void of_startBeyondFile_throws() {
        assertThatIllegalArgumentException().isThrownBy(() -> RangeRequest.of("bytes=1000-", 1000));
    }

    @Test
    @DisplayName("Content-Range 以實際讀到的長度為準")
    void contentRangeHeader_usesActualLength() {
        assertThat(RangeRequest.of("bytes=100-199", 1000).contentRangeHeader(50)).isEqualTo("bytes 100-149/1000");
    }
}
