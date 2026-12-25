package com.anthonyfu.model;

import java.time.LocalDate;

/** 個股最近一個交易日的收盤行情 */
public record MarketStock(LocalDate date, String symbol, String name, String market, String sector,
        Double open, Double high, Double low, double close, double change, double changePercent, long volume) {

    /** 成交值（元），以收盤價估算 */
    public double value() {
        return close * volume;
    }

    /** 尚未配對到股票基本資料時，產業別為 null */
    public MarketStock withStock(String stockName, String stockSector) {
        return new MarketStock(date, symbol, stockName, market, stockSector, open, high, low, close, change, changePercent, volume);
    }
}
