package com.anthonyfu.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("TaiwanMarketFormat：證交所與櫃買中心的格式")
class TaiwanMarketFormatTest {

    @ParameterizedTest
    @CsvSource({ "'1,234.5', 1234.5", "+5.00, 5", "-0.5, -0.5", "' 12 ', 12" })
    @DisplayName("數字可以有千分位與正負號")
    void number_isParsed(String text, double expected) {
        assertThat(TaiwanMarketFormat.number(text)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "--", "", "X", "除權息" })
    @DisplayName("沒有成交或不是數字時為 null")
    void number_notANumber_isNull(String text) {
        assertThat(TaiwanMarketFormat.number(text)).isNull();
    }

    @Test
    @DisplayName("民國年與西元年轉成同一天")
    void dates_areConverted() {
        long expected = LocalDate.of(2026, 1, 2).atStartOfDay(TaiwanMarketFormat.TAIPEI).toEpochSecond();

        assertThat(TaiwanMarketFormat.epochSecond("115/01/02")).isEqualTo(expected);
        assertThat(TaiwanMarketFormat.epochSecond("115/01/02＊")).isEqualTo(expected);
        assertThat(TaiwanMarketFormat.epochSecond("2026/01/02")).isEqualTo(expected);
        assertThat(TaiwanMarketFormat.compactDate("1150102")).isEqualTo("2026-01-02");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "115/13/40", "1151340", "115-01-02", "日期" })
    @DisplayName("日期不正確時為 null")
    void dates_invalid_areNull(String text) {
        assertThat(TaiwanMarketFormat.epochSecond(text)).isNull();
        assertThat(TaiwanMarketFormat.compactDate(text)).isNull();
    }
}
