package com.anthonyfu.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;

import com.anthonyfu.security.LoginUser;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 會員的自選股 */
@Service
@RequiredArgsConstructor
public class WatchlistService {

    private final DatabaseClient db;

    /** 自選股代號，先加入的排前面 */
    public Mono<List<String>> symbols(LoginUser user) {
        return db.sql("SELECT s.symbol FROM watchlists w JOIN stocks s ON s.id = w.stock_id WHERE w.user_id = :user ORDER BY w.added_at, w.id")
                .bind("user", user.id()).map(row -> row.get(0, String.class)).all().collectList();
    }

    /** 已經在自選股時不重複加入 */
    public Mono<Void> add(LoginUser user, String symbol) {
        return db.sql("SELECT id FROM stocks WHERE symbol = :symbol").bind("symbol", symbol).map(row -> row.get(0, Long.class)).one()
                .switchIfEmpty(Mono.error(new NoSuchElementException("找不到股票 " + symbol)))
                .flatMap(stock -> db.sql("INSERT INTO watchlists (user_id, stock_id) VALUES (:user, :stock) ON CONFLICT DO NOTHING")
                        .bind("user", user.id()).bind("stock", stock).then());
    }

    public Mono<Void> remove(LoginUser user, String symbol) {
        return db.sql("DELETE FROM watchlists WHERE user_id = :user AND stock_id = (SELECT id FROM stocks WHERE symbol = :symbol)")
                .bind("user", user.id()).bind("symbol", symbol).then();
    }
}
