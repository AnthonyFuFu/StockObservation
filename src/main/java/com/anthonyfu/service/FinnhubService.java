package com.anthonyfu.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.model.finnhub.FinnhubCandle;
import com.anthonyfu.model.finnhub.FinnhubProfile;
import com.anthonyfu.model.finnhub.FinnhubQuote;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Slf4j
@Service
public class FinnhubService {

    private static final List<String> US_INDEX_ETFS = List.of("SPY", "QQQ", "DIA");

    private final WebClient webClient;

    /** 金鑰放在標頭而不是網址，錯誤訊息與 log 才不會帶到金鑰 */
    public FinnhubService(WebClient webClient, @Value("${finnhub.api-key}") String apiKey) {
        this.webClient = webClient.mutate()
                .baseUrl("https://finnhub.io/api/v1")
                .defaultHeader("X-Finnhub-Token", apiKey)
                .build();
    }

    public Mono<FinnhubQuote> getQuote(String symbol) {
        return get(FinnhubQuote.class, "/quote?symbol={symbol}", symbol);
    }

    public Mono<FinnhubProfile> getProfile(String symbol) {
        return get(FinnhubProfile.class, "/stock/profile2?symbol={symbol}", symbol);
    }

    public Mono<List<CandlePoint>> getCandles(String symbol, String resolution, int days) {
        Instant now = Instant.now();
        return get(FinnhubCandle.class, "/stock/candle?symbol={symbol}&resolution={resolution}&from={from}&to={to}",
                symbol, resolution, now.minus(days, ChronoUnit.DAYS).getEpochSecond(), now.getEpochSecond())
                .map(this::toCandlePoints)
                .defaultIfEmpty(List.of());
    }

    /** 查詢失敗時記錄原因並回傳空的結果，畫面會顯示沒有資料 */
    private <T> Mono<T> get(Class<T> type, String uri, Object... parameters) {
        return webClient.get().uri(uri, parameters).retrieve().bodyToMono(type).onErrorResume(e -> {
            log.error("Finnhub {} {} 查詢失敗", type.getSimpleName(), parameters[0], e);
            return Mono.empty();
        });
    }

    public Mono<Map<String, FinnhubQuote>> getUsMarket() {
        return Flux.fromIterable(US_INDEX_ETFS)
                .flatMap(sym -> getQuote(sym)
                        .defaultIfEmpty(new FinnhubQuote())
                        .map(q -> Map.entry(sym, q)))
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    private List<CandlePoint> toCandlePoints(FinnhubCandle candle) {
        List<CandlePoint> result = new ArrayList<>();
        if (candle == null || !"ok".equals(candle.getS()) || candle.getT() == null) {
            return result;
        }
        for (int i = 0; i < candle.getT().size(); i++) {
            result.add(new CandlePoint(
                    candle.getT().get(i),
                    get(candle.getO(), i),
                    get(candle.getH(), i),
                    get(candle.getL(), i),
                    get(candle.getC(), i),
                    get(candle.getV(), i)));
        }
        return result;
    }

    private Double get(List<Double> list, int i) {
        return (list != null && i < list.size()) ? list.get(i) : null;
    }
}
