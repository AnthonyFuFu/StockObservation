package com.anthonyfu.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.model.Fundamentals;
import com.anthonyfu.model.MarketOverview;
import com.anthonyfu.service.FundamentalsService;
import com.anthonyfu.service.MarketService;
import com.anthonyfu.support.ControllerTestClient;

import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("MarketController：看盤 API")
class MarketControllerTest {

    @Mock
    private MarketService marketService;

    @Mock
    private FundamentalsService fundamentalsService;

    @InjectMocks
    private MarketController marketController;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = ControllerTestClient.of(marketController, null);
    }

    @Test
    @DisplayName("沒有條件時使用預設值")
    void stocks_default_usesVolumeAnd50() {
        when(marketService.stocks(any(), any(), any(), any(), any(), anyInt())).thenReturn(Mono.just(List.of()));

        client.get().uri("/market/stocks").exchange().expectStatus().isOk();
        verify(marketService).stocks("volume", null, null, null, null, 50);
    }

    @ParameterizedTest(name = "limit={0} → {1}")
    @CsvSource({ "0, 1", "9999, 200", "20, 20" })
    @DisplayName("筆數限制在 1 到 200")
    void stocks_limit_isClamped(int limit, int expected) {
        when(marketService.stocks(any(), any(), any(), any(), any(), anyInt())).thenReturn(Mono.just(List.of()));

        client.get().uri("/market/stocks?sort=up&symbols=2330&limit=" + limit).exchange().expectStatus().isOk();
        verify(marketService).stocks("up", null, null, null, Set.of("2330"), expected);
    }

    @Test
    @DisplayName("市場概況")
    void overview_returnsData() {
        when(marketService.overview()).thenReturn(Mono.just(new MarketOverview(LocalDate.of(2026, 1, 2), 3, 2, 1, 100, List.of())));

        client.get().uri("/market/overview").exchange().expectStatus().isOk().expectBody().jsonPath("$.up").isEqualTo(3);
    }

    @ParameterizedTest(name = "months={0} → {1}")
    @CsvSource({ "0, 1", "99, 6", "3, 3" })
    @DisplayName("日 K 最多查 6 個月")
    void candles_months_isClamped(int months, int expected) {
        when(marketService.candles("2330", expected)).thenReturn(Mono.just(List.of()));

        client.get().uri("/market/candles/2330?months=" + months).exchange().expectStatus().isOk();
        verify(marketService).candles("2330", expected);
    }

    @Test
    @DisplayName("技術指標以六個月的日 K 計算；基本面直接回傳")
    void indicatorsAndFundamentals_returnData() {
        when(marketService.candles("2330", 6)).thenReturn(Mono.just(List.of(new CandlePoint(1L, 9.0, 11.0, 8.0, 10.0, 1000.0))));
        when(fundamentalsService.of("2330")).thenReturn(Mono.just(new Fundamentals(null, null, null, List.of())));

        client.get().uri("/market/indicators/2330").exchange().expectStatus().isOk().expectBody().jsonPath("$.close").isEqualTo(10.0).jsonPath("$.ma5").isEmpty();
        client.get().uri("/market/fundamentals/2330").exchange().expectStatus().isOk().expectBody().jsonPath("$.dividends.length()").isEqualTo(0);
    }

    @ParameterizedTest
    @ValueSource(strings = { "abc", "23", "2330;DROP", "123456789" })
    @DisplayName("股票代號格式不正確時回 400")
    void candles_invalidSymbol_returnsBadRequest(String symbol) {
        client.get().uri("/market/candles/{symbol}", symbol).exchange().expectStatus().isBadRequest();
        verifyNoInteractions(marketService);
    }
}
