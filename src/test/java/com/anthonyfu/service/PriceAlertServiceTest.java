package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.anthonyfu.model.AlertDirection;
import com.anthonyfu.model.MarketStock;
import com.anthonyfu.model.view.AlertView;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.support.DatabaseFixture;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DataR2dbcTest
@Import({ PriceAlertService.class, WatchlistService.class })
@DisplayName("PriceAlertService、WatchlistService：到價提醒與自選股")
class PriceAlertServiceTest {

    @Autowired
    private DatabaseClient db;
    @Autowired
    private PriceAlertService alertService;
    @Autowired
    private WatchlistService watchlistService;
    @MockitoBean
    private MarketService marketService;

    private DatabaseFixture fixture;
    private LoginUser member;
    private LoginUser other;

    @BeforeEach
    void setUp() {
        fixture = new DatabaseFixture(db);
        fixture.clean();
        member = fixture.user("test_member", "MEMBER");
        other = fixture.user("test_other", "MEMBER");
        closesAt(1000);
    }

    @AfterEach
    void tearDown() {
        fixture.clean();
    }

    private void closesAt(double close) {
        when(marketService.stocks(any(), any(), any(), any(), any(), anyInt())).thenReturn(Mono.just(List.of(
                new MarketStock(LocalDate.now(), "2330", "台積電", "TWSE", "半導體業", close, close, close, close, 0.0, 0.0, 1L))));
    }

    private Mono<Void> create(AlertDirection direction, String price) {
        return alertService.create(member, "2330", direction, new BigDecimal(price));
    }

    @Test
    @DisplayName("收盤價達到條件後才通知，只通知一次，並可標記已讀")
    void checkAll_triggersReachedAlerts() {
        create(AlertDirection.ABOVE, "1050").block();
        create(AlertDirection.BELOW, "900").block();
        alertService.checkAll().block();
        assertThat(alertService.alertsOf(member).filter(a -> a.triggeredAt() != null).collectList().block()).isEmpty();

        closesAt(1060);
        alertService.checkAll().block();
        closesAt(1100);
        alertService.checkAll().block();

        AlertView first = alertService.alertsOf(member).blockFirst();
        assertThat(first.direction()).isEqualTo(AlertDirection.ABOVE);
        assertThat(first.triggeredPrice()).isEqualByComparingTo("1060");
        assertThat(first.isRead()).isFalse();
        alertService.markRead(member).block();
        assertThat(alertService.alertsOf(member).filter(AlertView::isRead).count().block()).isEqualTo(1);
    }

    @Test
    @DisplayName("已經達到的價格、重複的提醒與沒有行情的股票不能設定")
    void create_invalid_isRejected() {
        StepVerifier.create(create(AlertDirection.ABOVE, "900")).verifyErrorMessage("目前收盤價 1000.0 已經達到這個價格");
        create(AlertDirection.ABOVE, "1100").block();
        StepVerifier.create(create(AlertDirection.ABOVE, "1100.00")).verifyErrorMessage("已經設定過相同的提醒");
        StepVerifier.create(alertService.create(member, "9999", AlertDirection.ABOVE, BigDecimal.TEN)).verifyError(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("等待中的提醒最多 20 個")
    void create_overLimit_isRejected() {
        for (int i = 1; i <= 20; i++) create(AlertDirection.ABOVE, String.valueOf(1000 + i)).block();
        StepVerifier.create(create(AlertDirection.ABOVE, "2000")).verifyError(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("不能刪除別人的提醒")
    void delete_onlyOwn() {
        create(AlertDirection.ABOVE, "1100").block();
        Long id = alertService.alertsOf(member).single().block().id();

        alertService.delete(other, id).block();
        assertThat(alertService.alertsOf(member).count().block()).isEqualTo(1);
        alertService.delete(member, id).block();
        assertThat(alertService.alertsOf(member).count().block()).isZero();
    }

    @Test
    @DisplayName("自選股：重複加入只留一筆，各會員分開")
    void watchlist_addAndRemove() {
        watchlistService.add(member, "2330").block();
        watchlistService.add(member, "2317").block();
        watchlistService.add(member, "2330").block();

        assertThat(watchlistService.symbols(member).block()).containsExactly("2330", "2317");
        assertThat(watchlistService.symbols(other).block()).isEmpty();
        watchlistService.remove(member, "2330").block();
        assertThat(watchlistService.symbols(member).block()).containsExactly("2317");
        StepVerifier.create(watchlistService.add(member, "XXXX")).verifyError(NoSuchElementException.class);
    }
}
