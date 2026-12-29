package com.anthonyfu.service;

import static com.anthonyfu.common.TaiwanMarketFormat.TAIPEI;

import java.time.Duration;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.model.MarketOverview;
import com.anthonyfu.model.MarketStock;
import com.anthonyfu.model.entity.Stock;
import com.anthonyfu.repository.StockConceptRelationRepository;
import com.anthonyfu.repository.StockRepository;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 看盤資料：證交所與櫃買中心的收盤行情（免費公開資料，每個交易日收盤後更新）。
 * 兩個來源都有流量限制，因此結果會快取，不會每個訪客都重新查詢。
 */
@Slf4j
@Service
public class MarketService {

    private static final String TAIEX = "TAIEX";
    private static final int MAX_CACHED_MONTHS = 5000;

    private final TwseService twseService;
    private final TpexService tpexService;
    private final StockRepository stockRepository;
    private final StockConceptRelationRepository relationRepository;

    /** 全市場行情；查詢失敗時不快取，下一次請求會再試 */
    private final Mono<List<MarketStock>> market;
    private final Map<String, Mono<List<CandlePoint>>> months = new ConcurrentHashMap<>();

    public MarketService(TwseService twseService, TpexService tpexService, StockRepository stockRepository,
            StockConceptRelationRepository relationRepository) {
        this.twseService = twseService;
        this.tpexService = tpexService;
        this.stockRepository = stockRepository;
        this.relationRepository = relationRepository;
        this.market = cached(Mono.defer(this::loadMarket), Duration.ofMinutes(10));
    }

    /** 市場概況：漲跌家數、成交值與各產業表現 */
    public Mono<MarketOverview> overview() {
        return market.filter(list -> !list.isEmpty()).map(list -> {
            List<MarketStock> stocks = list.stream().filter(s -> !"ETF".equals(s.sector())).toList();
            List<MarketOverview.Sector> sectors = stocks.stream().filter(s -> !isBlank(s.sector()))
                    .collect(Collectors.groupingBy(MarketStock::sector)).entrySet().stream()
                    .map(e -> sector(e.getKey(), e.getValue())).filter(s -> s.value() > 0)
                    .sorted(Comparator.comparingDouble(MarketOverview.Sector::value).reversed()).toList();
            return new MarketOverview(list.getFirst().date(),
                    stocks.stream().filter(s -> s.change() > 0).count(), stocks.stream().filter(s -> s.change() < 0).count(),
                    stocks.stream().filter(s -> s.change() == 0).count(), list.stream().mapToDouble(MarketStock::value).sum(), sectors);
        });
    }

    private static MarketOverview.Sector sector(String name, List<MarketStock> stocks) {
        double value = stocks.stream().mapToDouble(MarketStock::value).sum();
        double weighted = stocks.stream().mapToDouble(s -> s.changePercent() * s.value()).sum();
        return new MarketOverview.Sector(name, stocks.size(), value == 0 ? 0 : weighted / value, value);
    }

    /** sort：volume 成交量、up 漲幅、down 跌幅；沒有條件的項目傳 null */
    public Mono<List<MarketStock>> stocks(String sort, String keyword, String category, String sector, Set<String> symbols, int limit) {
        String text = keyword == null ? "" : keyword.trim().toUpperCase();
        Predicate<MarketStock> matches = s -> (isBlank(sector) || sector.equals(s.sector()))
                && (symbols == null || symbols.isEmpty() || symbols.contains(s.symbol()))
                && (s.symbol().startsWith(text) || s.name().toUpperCase().contains(text));
        return Mono.zip(market, inCategory(category)).map(t -> t.getT1().stream()
                .filter(t.getT2()).filter(matches).sorted(order(sort)).limit(limit).toList());
    }

    private Mono<Predicate<MarketStock>> inCategory(String category) {
        if (isBlank(category)) return Mono.just(s -> true);
        return relationRepository.findStocksByCategoryCode(category.toUpperCase()).map(Stock::getSymbol)
                .collect(Collectors.toSet()).map(codes -> s -> codes.contains(s.symbol()));
    }

    private static Comparator<MarketStock> order(String sort) {
        return switch (sort) {
            case "up" -> Comparator.comparingDouble(MarketStock::changePercent).reversed();
            case "down" -> Comparator.comparingDouble(MarketStock::changePercent);
            default -> Comparator.comparingLong(MarketStock::volume).reversed();
        };
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** 個股（或 TAIEX 加權指數）最近幾個月的日 K */
    public Mono<List<CandlePoint>> candles(String symbol, int count) {
        YearMonth now = YearMonth.now(TAIPEI);
        return isOtc(symbol).map(otc -> providerFor(symbol, otc))
                .flatMap(provider -> Flux.fromStream(IntStream.range(0, count).map(i -> count - 1 - i).mapToObj(now::minusMonths))
                        .concatMap(month -> month(provider, symbol, month, month.equals(now)))
                        .flatMapIterable(Function.identity()).collectList());
    }

    /** 是不是上櫃股票；行情查詢失敗時當成上市 */
    private Mono<Boolean> isOtc(String symbol) {
        return market.map(list -> list.stream().anyMatch(s -> s.symbol().equals(symbol) && s.market().equals(TpexService.MARKET)))
                .onErrorReturn(false);
    }

    /** 依股票挑選日 K 的來源 */
    private StockCandleProvider providerFor(String symbol, boolean otc) {
        if (symbol.equals(TAIEX)) return (index, month) -> twseService.getTaiexCandles(month.atDay(1).format(DateTimeFormatter.BASIC_ISO_DATE));
        return otc ? tpexService::getStockCandles : twseService::getStockCandles;
    }

    private Mono<List<CandlePoint>> month(StockCandleProvider provider, String symbol, YearMonth month, boolean current) {
        if (months.size() > MAX_CACHED_MONTHS) months.clear();
        return months.computeIfAbsent(symbol + month, key ->
                // 間隔 0.5 秒，避免一次查詢多個月份時被來源網站封鎖
                cached(provider.candles(symbol, month).delaySubscription(Duration.ofMillis(500)), current ? Duration.ofMinutes(10) : Duration.ofHours(12))
        ).onErrorResume(e -> {
            log.warn("無法取得 {} {} 的日 K：{}", symbol, month, e.getMessage());
            return Mono.just(List.of());
        });
    }

    private Mono<List<MarketStock>> loadMarket() {
        Mono<List<MarketStock>> twse = twseService.getDailyQuotes().collectList();
        Mono<List<MarketStock>> tpex = tpexService.getDailyQuotes().collectList()
                .onErrorResume(e -> { log.warn("無法取得上櫃行情：{}", e.getMessage()); return Mono.just(List.of()); });
        Mono<Map<String, Stock>> stocks = stockRepository.findAll().collectMap(Stock::getSymbol);
        // 只留下股票基本資料裡有的代號，排除權證等商品
        return Mono.zip(twse, tpex, stocks).map(t -> Stream.concat(t.getT1().stream(), t.getT2().stream())
                .filter(s -> t.getT3().containsKey(s.symbol()))
                .map(s -> s.withStock(t.getT3().get(s.symbol()).getName(), t.getT3().get(s.symbol()).getSector())).toList());
    }

    /** 成功且有資料才快取 */
    private static <T> Mono<List<T>> cached(Mono<List<T>> source, Duration ttl) {
        return source.cache(list -> list.isEmpty() ? Duration.ofSeconds(30) : ttl, e -> Duration.ZERO, () -> Duration.ZERO);
    }
}
