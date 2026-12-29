package com.anthonyfu.service;

import java.time.YearMonth;
import java.util.List;

import com.anthonyfu.model.CandlePoint;

import reactor.core.publisher.Mono;

/**
 * 月 K 線來源的策略：加權指數、上市與上櫃各自查詢不同網站，
 * MarketService 依股票挑選其中一個，快取與合併月份的流程則共用。
 */
@FunctionalInterface
public interface StockCandleProvider {

    /** 指定月份的日 K；失敗時回報錯誤，由呼叫端決定要不要快取 */
    Mono<List<CandlePoint>> candles(String symbol, YearMonth month);
}
