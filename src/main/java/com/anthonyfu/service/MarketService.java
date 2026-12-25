package com.anthonyfu.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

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

    private static final String TWSE = "https://openapi.twse.com.tw/v1/exchangeReport/STOCK_DAY_ALL";
    private static final String TPEX = "https://www.tpex.org.tw/openapi/v1/tpex_mainboard_daily_close_quotes";
    private static final String TPEX_MONTH = "https://www.tpex.org.tw/www/zh-tw/afterTrading/tradingStock?code={code}&date={date}&response=json";
    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");

    private final WebClient webClient;
    private final TwseService twseService;
    private final StockRepository stockRepository;
    private final StockConceptRelationRepository relationRepository;

    /** 全市場行情；查詢失敗時不快取，下一次請求會再試 */
    private final Mono<List<MarketStock>> market;
    private final Map<String, Mono<List<CandlePoint>>> months = new ConcurrentHashMap<>();

    public MarketService(WebClient webClient, TwseService twseService, StockRepository stockRepository,
            StockConceptRelationRepository relationRepository) {
        this.webClient = webClient;
        this.twseService = twseService;
        this.stockRepository = stockRepository;
        this.relationRepository = relationRepository;
        this.market = cached(loadMarket(), Duration.ofMinutes(10));
    }

    /** 市場概況：漲跌家數、成交值與各產業表現 */
    public Mono<MarketOverview> overview() {
        return market.filter(list -> !list.isEmpty()).map(list -> {
            List<MarketStock> stocks = list.stream().filter(s -> !"ETF".equals(s.sector())).toList();
            List<MarketOverview.Sector> sectors = stocks.stream().filter(s -> s.sector() != null && !s.sector().isBlank())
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
        Mono<Set<String>> inCategory = category == null || category.isBlank() ? Mono.just(Set.of())
                : relationRepository.findStocksByCategoryCode(category.toUpperCase()).map(Stock::getSymbol).collect(Collectors.toSet());
        String text = keyword == null ? "" : keyword.trim().toUpperCase();
        Comparator<MarketStock> order = switch (sort) {
            case "up" -> Comparator.comparingDouble(MarketStock::changePercent).reversed();
            case "down" -> Comparator.comparingDouble(MarketStock::changePercent);
            default -> Comparator.comparingLong(MarketStock::volume).reversed();
        };
        return Mono.zip(market, inCategory).map(t -> t.getT1().stream()
                .filter(s -> category == null || category.isBlank() || t.getT2().contains(s.symbol()))
                .filter(s -> sector == null || sector.isBlank() || sector.equals(s.sector()))
                .filter(s -> symbols == null || symbols.isEmpty() || symbols.contains(s.symbol()))
                .filter(s -> text.isEmpty() || s.symbol().startsWith(text) || s.name().toUpperCase().contains(text))
                .sorted(order).limit(limit).toList());
    }

    /** 個股（或 TAIEX 加權指數）最近幾個月的日 K */
    public Mono<List<CandlePoint>> candles(String symbol, int count) {
        YearMonth now = YearMonth.now(TAIPEI);
        return market.map(list -> list.stream().anyMatch(s -> s.symbol().equals(symbol) && s.market().equals("TPEx")))
                .onErrorReturn(false)
                .flatMap(otc -> Flux.fromStream(IntStream.range(0, count).map(i -> count - 1 - i).mapToObj(now::minusMonths))
                        .concatMap(month -> month(symbol, month, otc, month.equals(now)))
                        .flatMapIterable(Function.identity()).collectList());
    }

    private Mono<List<CandlePoint>> month(String symbol, YearMonth month, boolean otc, boolean current) {
        if (months.size() > 5000) months.clear();
        return months.computeIfAbsent(symbol + month, key -> {
            LocalDate first = month.atDay(1);
            Mono<List<CandlePoint>> load = symbol.equals("TAIEX") ? twseService.getTaiexCandles(first.format(DateTimeFormatter.BASIC_ISO_DATE))
                    : otc ? tpexMonth(symbol, first) : twseService.getStockCandles(symbol, first);
            // 間隔 0.5 秒，避免一次查詢多個月份時被來源網站封鎖
            return cached(load.delaySubscription(Duration.ofMillis(500)), current ? Duration.ofMinutes(10) : Duration.ofHours(12));
        }).onErrorResume(e -> {
            log.warn("無法取得 {} {} 的日 K：{}", symbol, month, e.getMessage());
            return Mono.just(List.of());
        });
    }

    private Mono<List<CandlePoint>> tpexMonth(String symbol, LocalDate first) {
        return webClient.get().uri(TPEX_MONTH, symbol, first.toString().replace('-', '/')).retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() { })
                .map(body -> body.get("tables") instanceof List<?> tables && !tables.isEmpty()
                        && tables.getFirst() instanceof Map<?, ?> table && table.get("data") instanceof List<?> rows
                        ? rows.stream().map(row -> tpexCandle((List<?>) row)).filter(c -> c != null).toList()
                        : List.of());
    }

    /** 欄位：日期、成交張數、成交仟元、開盤、最高、最低、收盤 */
    private CandlePoint tpexCandle(List<?> row) {
        String[] date = row.get(0).toString().replaceAll("[^0-9/]", "").split("/");
        Double close = number(row.get(6));
        if (date.length != 3 || close == null) return null;
        long time = LocalDate.of(Integer.parseInt(date[0]) + 1911, Integer.parseInt(date[1]), Integer.parseInt(date[2]))
                .atStartOfDay(TAIPEI).toEpochSecond();
        Double lots = number(row.get(1));
        return new CandlePoint(time, number(row.get(3)), number(row.get(4)), number(row.get(5)), close, lots == null ? null : lots * 1000);
    }

    private Mono<List<MarketStock>> loadMarket() {
        Mono<List<MarketStock>> twse = rows(TWSE).mapNotNull(r -> quote(r, "TWSE", "Code", "Name", "OpeningPrice", "HighestPrice",
                "LowestPrice", "ClosingPrice", "TradeVolume")).collectList();
        Mono<List<MarketStock>> tpex = rows(TPEX).mapNotNull(r -> quote(r, "TPEx", "SecuritiesCompanyCode", "CompanyName", "Open", "High",
                "Low", "Close", "TradingShares")).collectList()
                .onErrorResume(e -> { log.warn("無法取得上櫃行情：{}", e.getMessage()); return Mono.just(List.of()); });
        Mono<Map<String, Stock>> stocks = stockRepository.findAll().collectMap(Stock::getSymbol);
        // 只留下股票基本資料裡有的代號，排除權證等商品
        return Mono.zip(twse, tpex, stocks).map(t -> Stream.concat(t.getT1().stream(), t.getT2().stream())
                .filter(s -> t.getT3().containsKey(s.symbol()))
                .map(s -> s.withStock(t.getT3().get(s.symbol()).getName(), t.getT3().get(s.symbol()).getSector())).toList());
    }

    private Flux<Map<String, String>> rows(String url) {
        return webClient.get().uri(url).header("User-Agent", "Mozilla/5.0").retrieve()
                .bodyToFlux(new ParameterizedTypeReference<Map<String, String>>() { });
    }

    private MarketStock quote(Map<String, String> r, String market, String code, String name, String open, String high, String low,
            String close, String volume) {
        Double price = number(r.get(close));
        Double change = number(r.get("Change"));
        String date = r.get("Date");
        if (price == null || date == null || date.length() != 7) return null;
        double diff = change == null ? 0 : change;
        double previous = price - diff;
        Double shares = number(r.get(volume));
        LocalDate day = LocalDate.of(Integer.parseInt(date.substring(0, 3)) + 1911, Integer.parseInt(date.substring(3, 5)), Integer.parseInt(date.substring(5)));
        return new MarketStock(day, r.get(code), r.get(name), market, null, number(r.get(open)), number(r.get(high)), number(r.get(low)),
                price, diff, previous == 0 ? 0 : diff / previous * 100, shares == null ? 0 : shares.longValue());
    }

    private static Double number(Object value) {
        try {
            return value == null ? null : Double.valueOf(value.toString().replaceAll("[,+\\s]", ""));
        } catch (NumberFormatException e) {
            return null; // 沒有成交時來源會給「--」
        }
    }

    /** 成功且有資料才快取 */
    private static <T> Mono<List<T>> cached(Mono<List<T>> source, Duration ttl) {
        return source.cache(list -> list.isEmpty() ? Duration.ofSeconds(30) : ttl, e -> Duration.ZERO, () -> Duration.ZERO);
    }
}
