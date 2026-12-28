package com.anthonyfu.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.anthonyfu.model.entity.Stock;
import com.anthonyfu.model.entity.StockPrice;
import com.anthonyfu.model.entity.StockQuote;
import com.anthonyfu.service.StockService;
import com.anthonyfu.support.ControllerTestClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("StockController：股票 API")
class StockControllerTest {

    private final Stock tsmc = Stock.builder().id(1L).symbol("2330").name("台積電").build();

    @Mock
    private StockService stockService;

    @InjectMocks
    private StockController stockController;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = ControllerTestClient.of(stockController, null);
    }

    @Test
    @DisplayName("清單、單一股票、報價與漲跌排行")
    void queries_returnOk() {
        when(stockService.getAllStocks()).thenReturn(Flux.just(tsmc));
        when(stockService.getStockBySymbol("2330")).thenReturn(Mono.just(tsmc));
        when(stockService.getCurrentQuote("2330")).thenReturn(Mono.just(StockQuote.builder().id(5L).build()));
        when(stockService.getTopGainers(10)).thenReturn(Flux.just(tsmc));
        when(stockService.getTopLosers(3)).thenReturn(Flux.just(tsmc));

        client.get().uri("/stocks").exchange().expectStatus().isOk().expectBody().jsonPath("$[0].name").isEqualTo("台積電");
        client.get().uri("/stocks/2330").exchange().expectBody().jsonPath("$.symbol").isEqualTo("2330");
        client.get().uri("/stocks/2330/quote").exchange().expectBody().jsonPath("$.id").isEqualTo(5);
        client.get().uri("/stocks/top-gainers").exchange().expectBody().jsonPath("$.length()").isEqualTo(1);
        client.get().uri("/stocks/top-losers?limit=3").exchange().expectBody().jsonPath("$.length()").isEqualTo(1);
    }

    @Test
    @DisplayName("歷史股價：日期必填且格式要正確")
    void history_checksDates() {
        when(stockService.getHistoricalPrices("2330", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))).thenReturn(Flux.just(StockPrice.builder().id(9L).build()));

        client.get().uri("/stocks/2330/history?from=2026-01-01&to=2026-01-31").exchange().expectStatus().isOk().expectBody().jsonPath("$[0].id").isEqualTo(9);
        client.get().uri("/stocks/2330/history?from=abc&to=2026-01-31").exchange().expectStatus().isBadRequest();
        client.get().uri("/stocks/2330/history").exchange().expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("新增回 201、更新回 200、刪除回 204")
    void write_returnsStatus() {
        when(stockService.createStock(any())).thenReturn(Mono.just(tsmc));
        when(stockService.updateStock(eq("2330"), any())).thenReturn(Mono.just(tsmc));
        when(stockService.deleteStock("2330")).thenReturn(Mono.empty());

        client.post().uri("/stocks").bodyValue(tsmc).exchange().expectStatus().isCreated();
        client.put().uri("/stocks/2330").bodyValue(tsmc).exchange().expectStatus().isOk();
        client.delete().uri("/stocks/2330").exchange().expectStatus().isNoContent();
        verify(stockService).deleteStock("2330");
    }
}
