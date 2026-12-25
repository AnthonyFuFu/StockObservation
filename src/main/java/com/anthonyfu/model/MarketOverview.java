package com.anthonyfu.model;

import java.time.LocalDate;
import java.util.List;

/** 最近一個交易日的市場概況；家數與產業不含 ETF，value 為成交值（元） */
public record MarketOverview(LocalDate date, long up, long down, long flat, double value, List<Sector> sectors) {

    /** changePercent 以成交值加權，成交越熱絡的股票影響越大 */
    public record Sector(String name, int count, double changePercent, double value) {
    }
}
