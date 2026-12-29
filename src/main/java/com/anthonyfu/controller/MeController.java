package com.anthonyfu.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.anthonyfu.model.AlertDirection;
import com.anthonyfu.model.view.AlertView;
import com.anthonyfu.model.view.MentorView;
import com.anthonyfu.model.view.OrderView;
import com.anthonyfu.model.view.ProgressView;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.LearningService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.MembershipService;
import com.anthonyfu.service.PriceAlertService;
import com.anthonyfu.service.WatchlistService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 會員自己的資料：訂閱、課程、自選股與到價提醒 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/me")
public class MeController {

    private static final BigDecimal MAX_PRICE = new BigDecimal("1000000");

    private final CatalogService catalogService;
    private final MembershipService membershipService;
    private final LiveRoomService liveRoomService;
    private final LearningService learningService;
    private final WatchlistService watchlistService;
    private final PriceAlertService alertService;

    public record Overview(List<MentorView.Card> mentors, List<OrderView> orders, List<ProgressView> progress) {
    }

    @GetMapping
    public Mono<Overview> overview(@AuthenticationPrincipal LoginUser user) {
        Mono<Set<Long>> ids = membershipService.subscribedMentorIds(user).collect(Collectors.toSet());
        Mono<List<MentorView.Card>> mentors = Mono.zip(ids, liveRoomService.getLiveRoomIdsByMentor())
                .flatMap(t -> catalogService.publishedMentors().filter(m -> t.getT1().contains(m.id()))
                        .map(m -> m.toCard(t.getT2().get(m.id()), true)).collectList());
        return Mono.zip(mentors, membershipService.ordersOf(user).collectList(), learningService.progressOf(user).collectList())
                .map(t -> new Overview(t.getT1(), t.getT2(), t.getT3()));
    }

    // ── 自選股 ──

    @GetMapping("/watchlist")
    public Mono<List<String>> watchlist(@AuthenticationPrincipal LoginUser user) {
        return watchlistService.symbols(user);
    }

    @PutMapping("/watchlist/{symbol}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> addToWatchlist(@PathVariable String symbol, @AuthenticationPrincipal LoginUser user) {
        return watchlistService.add(user, symbol);
    }

    @DeleteMapping("/watchlist/{symbol}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> removeFromWatchlist(@PathVariable String symbol, @AuthenticationPrincipal LoginUser user) {
        return watchlistService.remove(user, symbol);
    }

    // ── 到價提醒 ──

    public record NewAlert(String symbol, AlertDirection direction, BigDecimal price) {
    }

    @GetMapping("/alerts")
    public Flux<AlertView> alerts(@AuthenticationPrincipal LoginUser user) {
        return alertService.alertsOf(user);
    }

    @PostMapping("/alerts")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Void> createAlert(@RequestBody NewAlert alert, @AuthenticationPrincipal LoginUser user) {
        if (alert.symbol() == null || alert.direction() == null || alert.price() == null || alert.price().signum() <= 0
                || alert.price().compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("請填寫正確的價格");
        }
        return alertService.create(user, alert.symbol(), alert.direction(), alert.price());
    }

    @PostMapping("/alerts/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> readAlerts(@AuthenticationPrincipal LoginUser user) {
        return alertService.markRead(user);
    }

    @DeleteMapping("/alerts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteAlert(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return alertService.delete(user, id);
    }
}
