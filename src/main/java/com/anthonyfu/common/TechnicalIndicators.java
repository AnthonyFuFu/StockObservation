package com.anthonyfu.common;

import java.util.ArrayList;
import java.util.List;

import com.anthonyfu.model.CandlePoint;

/**
 * 以日 K 計算的技術指標，取最後一個交易日的數值；資料天數不足的指標為 null。
 * 參數採用台股看盤軟體常見的設定：RSI 14、KD 9、MACD 12/26/9、布林通道 20 日 2 倍標準差。
 */
public record TechnicalIndicators(int days, Double close, Double ma5, Double ma20, Double ma60, Double rsi, Double k, Double d,
        Double macd, Double macdSignal, Double bollingerUpper, Double bollingerLower, Double bias20) {

    private static final int RSI_DAYS = 14;
    private static final int KD_DAYS = 9;
    private static final int FAST = 12, SLOW = 26, SIGNAL = 9;

    public static TechnicalIndicators of(List<CandlePoint> candles) {
        double[] closes = candles.stream().mapToDouble(CandlePoint::getClose).toArray();
        int n = closes.length;
        Double ma20 = average(closes, 20);
        Double deviation = ma20 == null ? null : deviation(closes, 20, ma20);
        double[] kd = kd(candles);
        double[] macd = macd(closes);
        return new TechnicalIndicators(n, n == 0 ? null : closes[n - 1], average(closes, 5), ma20, average(closes, 60), rsi(closes),
                kd == null ? null : kd[0], kd == null ? null : kd[1],
                macd == null ? null : macd[0], macd == null ? null : macd[1],
                ma20 == null ? null : ma20 + 2 * deviation, ma20 == null ? null : ma20 - 2 * deviation,
                ma20 == null ? null : (closes[n - 1] - ma20) / ma20 * 100);
    }

    private static Double average(double[] values, int days) {
        if (values.length < days) return null;
        double sum = 0;
        for (int i = values.length - days; i < values.length; i++) sum += values[i];
        return sum / days;
    }

    private static double deviation(double[] values, int days, double average) {
        double sum = 0;
        for (int i = values.length - days; i < values.length; i++) sum += Math.pow(values[i] - average, 2);
        return Math.sqrt(sum / days);
    }

    /** Wilder 平滑法：先取前 14 天的平均漲跌幅，之後逐日平滑 */
    private static Double rsi(double[] closes) {
        if (closes.length <= RSI_DAYS) return null;
        double gain = 0, loss = 0;
        for (int i = 1; i < closes.length; i++) {
            double change = closes[i] - closes[i - 1], up = Math.max(change, 0), down = Math.max(-change, 0);
            if (i <= RSI_DAYS) {
                gain += up / RSI_DAYS;
                loss += down / RSI_DAYS;
            } else {
                gain = (gain * (RSI_DAYS - 1) + up) / RSI_DAYS;
                loss = (loss * (RSI_DAYS - 1) + down) / RSI_DAYS;
            }
        }
        if (gain + loss == 0) return 50.0; // 完全沒有漲跌
        return 100 * gain / (gain + loss);
    }

    /** K、D 從 50 開始，每天以三分之一的權重更新 */
    private static double[] kd(List<CandlePoint> candles) {
        List<CandlePoint> valid = new ArrayList<>(candles);
        valid.removeIf(c -> c.getHigh() == null || c.getLow() == null);
        if (valid.size() < KD_DAYS) return null;
        double k = 50, d = 50;
        for (int i = KD_DAYS - 1; i < valid.size(); i++) {
            List<CandlePoint> window = valid.subList(i - KD_DAYS + 1, i + 1);
            double high = window.stream().mapToDouble(CandlePoint::getHigh).max().orElseThrow();
            double low = window.stream().mapToDouble(CandlePoint::getLow).min().orElseThrow();
            double rsv = high == low ? 50 : (valid.get(i).getClose() - low) / (high - low) * 100;
            k = k * 2 / 3 + rsv / 3;
            d = d * 2 / 3 + k / 3;
        }
        return new double[] { k, d };
    }

    /** 快線（DIF）與訊號線 */
    private static double[] macd(double[] closes) {
        if (closes.length < SLOW + SIGNAL) return null;
        double fast = closes[0], slow = closes[0], signal = 0;
        for (int i = 1; i < closes.length; i++) {
            fast += (closes[i] - fast) * 2 / (FAST + 1);
            slow += (closes[i] - slow) * 2 / (SLOW + 1);
            signal += (fast - slow - signal) * 2 / (SIGNAL + 1);
        }
        return new double[] { fast - slow, signal };
    }
}
