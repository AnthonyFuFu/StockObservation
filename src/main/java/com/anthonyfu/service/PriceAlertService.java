package com.anthonyfu.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.anthonyfu.model.AlertDirection;
import com.anthonyfu.model.MarketStock;
import com.anthonyfu.model.view.AlertView;
import com.anthonyfu.security.LoginUser;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 到價提醒。行情每個交易日收盤後更新一次，因此以收盤價判斷，不是盤中即時價 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PriceAlertService {

    private static final int MAX_WAITING = 20;

    private static final String ALERTS = """
            SELECT a.id, s.symbol, s.name, a.direction, a.price, a.triggered_at, a.triggered_price, a.is_read
            FROM price_alerts a JOIN stocks s ON s.id = a.stock_id
            """;

    private final DatabaseClient db;
    private final MarketService marketService;

    public Flux<AlertView> alertsOf(LoginUser user) {
        return db.sql(ALERTS + "WHERE a.user_id = :user ORDER BY a.triggered_at DESC NULLS LAST, a.id DESC").bind("user", user.id())
                .mapProperties(AlertView.class).all();
    }

    /** 收盤價已經達到條件時不建立，避免一設定就通知 */
    public Mono<Void> create(LoginUser user, String symbol, AlertDirection direction, BigDecimal target) {
        BigDecimal price = target.setScale(2, RoundingMode.HALF_UP);
        return Mono.zip(quote(symbol), waitingCount(user)).flatMap(t -> {
            BigDecimal close = t.getT1();
            if (t.getT2() >= MAX_WAITING) return Mono.error(new IllegalArgumentException("最多設定 " + MAX_WAITING + " 個提醒，請先刪除不需要的"));
            if (direction.isReached(close, price)) return Mono.error(new IllegalArgumentException("目前收盤價 " + close.toPlainString() + " 已經達到這個價格"));
            return db.sql("""
                    INSERT INTO price_alerts (user_id, stock_id, direction, price)
                    SELECT :user, id, :direction, :price FROM stocks WHERE symbol = :symbol
                    """).bind("user", user.id()).bind("direction", direction.name()).bind("price", price).bind("symbol", symbol).then();
        }).onErrorMap(DuplicateKeyException.class, e -> new IllegalArgumentException("已經設定過相同的提醒"));
    }

    public Mono<Void> delete(LoginUser user, Long id) {
        return db.sql("DELETE FROM price_alerts WHERE id = :id AND user_id = :user").bind("id", id).bind("user", user.id()).then();
    }

    public Mono<Void> markRead(LoginUser user) {
        return db.sql("UPDATE price_alerts SET is_read = TRUE WHERE user_id = :user AND triggered_at IS NOT NULL").bind("user", user.id()).then();
    }

    /** 行情有快取，沒有等待中的提醒時不會查詢 */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT30M")
    public void checkOnSchedule() {
        checkAll().subscribe(count -> { if (count > 0) log.info("{} 個到價提醒達到條件", count); }, e -> log.warn("到價提醒檢查失敗：{}", e.getMessage()));
    }

    /** 比對所有等待中的提醒，回傳這次達到條件的數量 */
    Mono<Long> checkAll() {
        return db.sql(ALERTS + "WHERE a.triggered_at IS NULL").mapProperties(AlertView.class).all().collectList()
                .filter(waiting -> !waiting.isEmpty())
                .zipWhen(waiting -> closes(waiting.stream().map(AlertView::symbol).collect(Collectors.toSet())))
                .flatMapMany(t -> Flux.fromIterable(t.getT1())
                        .filter(a -> t.getT2().containsKey(a.symbol()) && a.direction().isReached(t.getT2().get(a.symbol()), a.price()))
                        .concatMap(a -> trigger(a.id(), t.getT2().get(a.symbol()))))
                .count();
    }

    private Mono<Long> trigger(Long id, BigDecimal close) {
        return db.sql("UPDATE price_alerts SET triggered_at = CURRENT_TIMESTAMP, triggered_price = :close WHERE id = :id")
                .bind("close", close).bind("id", id).fetch().rowsUpdated();
    }

    private Mono<Long> waitingCount(LoginUser user) {
        return db.sql("SELECT COUNT(*) FROM price_alerts WHERE user_id = :user AND triggered_at IS NULL").bind("user", user.id())
                .map(row -> row.get(0, Long.class)).one();
    }

    private Mono<BigDecimal> quote(String symbol) {
        return closes(Set.of(symbol)).flatMap(closes -> Mono.justOrEmpty(closes.get(symbol)))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("這檔股票目前沒有收盤價，無法設定提醒")));
    }

    private Mono<Map<String, BigDecimal>> closes(Set<String> symbols) {
        return marketService.stocks("volume", null, null, null, symbols, symbols.size())
                .map(list -> list.stream().collect(Collectors.toMap(MarketStock::symbol, s -> BigDecimal.valueOf(s.close()))));
    }
}
