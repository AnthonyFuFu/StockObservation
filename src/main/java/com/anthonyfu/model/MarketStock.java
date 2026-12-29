package com.anthonyfu.model;

import java.time.LocalDate;

/** 個股最近一個交易日的收盤行情 */
public record MarketStock(LocalDate date, String symbol, String name, String market, String sector,
        Double open, Double high, Double low, double close, double change, double changePercent, long volume) {

    /** 由來源網站的收盤行情建立；當天沒有成交或日期不正確時回傳 null */
    public static MarketStock daily(String market, LocalDate date, String symbol, String name,
            Double open, Double high, Double low, Double close, Double change, Double volume) {
        if (date == null || close == null) return null;
        double diff = change == null ? 0 : change;
        double previous = close - diff;
        return new MarketStock(date, symbol, name, market, null, open, high, low, close, diff,
                previous == 0 ? 0 : diff / previous * 100, volume == null ? 0 : volume.longValue());
    }

    /** 成交值（元），以收盤價估算 */
    public double value() {
        return close * volume;
    }

    /** 尚未配對到股票基本資料時，產業別為 null */
    public MarketStock withStock(String stockName, String stockSector) {
        return new MarketStock(date, symbol, stockName, market, stockSector, open, high, low, close, change, changePercent, volume);
    }
}
