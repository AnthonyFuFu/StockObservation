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

import com.anthonyfu.model.entity.StockPrice;
import com.anthonyfu.service.StockPriceService;
import com.anthonyfu.support.ControllerTestClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("StockPriceController：歷史股價 API")
class StockPriceControllerTest {

    private final StockPrice price = StockPrice.builder().id(9L).stockId(1L).build();

    @Mock
    private StockPriceService stockPriceService;

    @InjectMocks
    private StockPriceController stockPriceController;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = ControllerTestClient.of(stockPriceController, null);
    }

    @Test
    @DisplayName("全部、日期區間與最近 30 筆")
    void queries_returnOk() {
        when(stockPriceService.getPricesBySymbol("2330")).thenReturn(Flux.just(price));
        when(stockPriceService.getPricesBySymbolAndDateRange("2330", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))).thenReturn(Flux.just(price));
        when(stockPriceService.getLatestPrices("2330", 30)).thenReturn(Flux.just(price));

        for (String path : new String[] { "", "/range?from=2026-01-01&to=2026-01-31", "/latest" }) {
            client.get().uri("/stocks/2330/prices" + path).exchange().expectStatus().isOk().expectBody().jsonPath("$[0].id").isEqualTo(9);
        }
    }

    @Test
    @DisplayName("新增回 201、更新回 200、刪除回 204")
    void write_returnsStatus() {
        when(stockPriceService.createPrice(any())).thenReturn(Mono.just(price));
        when(stockPriceService.updatePrice(eq(9L), any())).thenReturn(Mono.just(price));
        when(stockPriceService.deletePrice(9L)).thenReturn(Mono.empty());

        client.post().uri("/stocks/2330/prices").bodyValue(price).exchange().expectStatus().isCreated();
        client.put().uri("/stocks/2330/prices/9").bodyValue(price).exchange().expectStatus().isOk();
        client.delete().uri("/stocks/2330/prices/9").exchange().expectStatus().isNoContent();
        verify(stockPriceService).deletePrice(9L);
    }
}
