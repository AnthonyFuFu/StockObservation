package com.anthonyfu.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.anthonyfu.model.CandlePoint;

@DisplayName("TechnicalIndicators：技術指標")
class TechnicalIndicatorsTest {

    private static List<CandlePoint> candles(int days, IntToDoubleFunction close) {
        return IntStream.rangeClosed(1, days).mapToObj(i -> {
            double c = close.applyAsDouble(i);
            return new CandlePoint((long) i, c, c + 1, c - 1, c, 1000.0);
        }).toList();
    }

    @Test
    @DisplayName("每天漲 1 元：均線、布林通道與乖離率")
    void rising_averagesAndBands() {
        var result = TechnicalIndicators.of(candles(60, i -> i));

        assertThat(result.close()).isEqualTo(60);
        assertThat(result.ma5()).isEqualTo(58);
        assertThat(result.ma20()).isEqualTo(50.5);
        assertThat(result.ma60()).isEqualTo(30.5);
        double deviation = Math.sqrt((20 * 20 - 1) / 12.0);
        assertThat(result.bollingerUpper()).isCloseTo(50.5 + 2 * deviation, within(1e-9));
        assertThat(result.bollingerLower()).isCloseTo(50.5 - 2 * deviation, within(1e-9));
        assertThat(result.bias20()).isCloseTo(9.5 / 50.5 * 100, within(1e-9));
    }

    @Test
    @DisplayName("一直漲時 RSI 為 100、KD 偏高、MACD 為正；一直跌時相反")
    void trend_oscillators() {
        var up = TechnicalIndicators.of(candles(60, i -> 100 + i));
        var down = TechnicalIndicators.of(candles(60, i -> 200 - i));

        assertThat(up.rsi()).isEqualTo(100);
        assertThat(up.k()).isGreaterThan(80).isGreaterThanOrEqualTo(up.d());
        assertThat(up.macd()).isPositive();
        assertThat(down.rsi()).isZero();
        assertThat(down.k()).isLessThan(20);
        assertThat(down.macd()).isNegative();
    }

    @Test
    @DisplayName("價格完全沒有變動時指標在中間，不會除以零")
    void flat_isNeutral() {
        var result = TechnicalIndicators.of(candles(40, i -> 50));

        assertThat(result.rsi()).isEqualTo(50);
        assertThat(result.k()).isCloseTo(50, within(1e-9));
        assertThat(result.macd()).isZero();
    }

    @Test
    @DisplayName("資料天數不足時為 null")
    void shortHistory_isNull() {
        var result = TechnicalIndicators.of(candles(6, i -> i));

        assertThat(result.ma5()).isEqualTo(4);
        assertThat(result.ma20()).isNull();
        assertThat(result.rsi()).isNull();
        assertThat(result.k()).isNull();
        assertThat(result.macd()).isNull();
        assertThat(result.bollingerUpper()).isNull();
        assertThat(TechnicalIndicators.of(List.of()).close()).isNull();
    }
}
