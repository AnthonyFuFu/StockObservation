package com.anthonyfu.controller;

import java.util.List;
import java.util.Set;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anthonyfu.common.TechnicalIndicators;
import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.model.Fundamentals;
import com.anthonyfu.model.MarketOverview;
import com.anthonyfu.model.MarketStock;
import com.anthonyfu.service.FundamentalsService;
import com.anthonyfu.service.MarketService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 看盤頁使用的台股收盤行情 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/market")
public class MarketController {

    private final MarketService marketService;
    private final FundamentalsService fundamentalsService;

    // GET /api/market/stocks?sort=up&category=AI&limit=50
    @GetMapping("/stocks")
    public Mono<List<MarketStock>> stocks(@RequestParam(defaultValue = "volume") String sort,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String category,
            @RequestParam(required = false) String sector,
            @RequestParam(required = false) Set<String> symbols, @RequestParam(defaultValue = "50") int limit) {
        return marketService.stocks(sort, keyword, category, sector, symbols, Math.clamp(limit, 1, 200));
    }

    // GET /api/market/overview
    @GetMapping("/overview")
    public Mono<MarketOverview> overview() {
        return marketService.overview();
    }

    // GET /api/market/candles/2330?months=3
    @GetMapping("/candles/{symbol}")
    public Mono<List<CandlePoint>> candles(@PathVariable String symbol, @RequestParam(defaultValue = "3") int months) {
        return marketService.candles(requireSymbol(symbol), Math.clamp(months, 1, 6));
    }

    // GET /api/market/indicators/2330：以最近六個月的日 K 計算
    @GetMapping("/indicators/{symbol}")
    public Mono<TechnicalIndicators> indicators(@PathVariable String symbol) {
        return marketService.candles(requireSymbol(symbol), 6).map(TechnicalIndicators::of);
    }

    // GET /api/market/fundamentals/2330
    @GetMapping("/fundamentals/{symbol}")
    public Mono<Fundamentals> fundamentals(@PathVariable String symbol) {
        return fundamentalsService.of(requireSymbol(symbol));
    }

    private static String requireSymbol(String symbol) {
        if (!symbol.matches("[0-9A-Z]{4,8}")) throw new IllegalArgumentException("股票代號格式不正確");
        return symbol;
    }
}
