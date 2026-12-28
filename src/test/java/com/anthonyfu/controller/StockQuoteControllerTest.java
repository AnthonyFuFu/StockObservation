package com.anthonyfu.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.anthonyfu.model.entity.StockQuote;
import com.anthonyfu.service.StockQuoteService;
import com.anthonyfu.support.ControllerTestClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
@DisplayName("StockQuoteController：報價 API")
class StockQuoteControllerTest {

    private final StockQuote quote = StockQuote.builder().id(5L).build();

    @Mock
    private StockQuoteService stockQuoteService;

    @InjectMocks
    private StockQuoteController stockQuoteController;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = ControllerTestClient.of(stockQuoteController, null);
    }

    @Test
    @DisplayName("依代號、漲跌幅與產業查詢")
    void queries_returnOk() {
        when(stockQuoteService.getQuoteBySymbol("2330")).thenReturn(Mono.just(quote));
        when(stockQuoteService.getTopMovers(10)).thenReturn(Flux.just(quote));
        when(stockQuoteService.getQuotesBySector("半導體業")).thenReturn(Flux.just(quote));

        client.get().uri("/quotes/2330").exchange().expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(5);
        client.get().uri("/quotes/top-movers").exchange().expectBody().jsonPath("$[0].id").isEqualTo(5);
        client.get().uri("/quotes/sector/半導體業").exchange().expectBody().jsonPath("$[0].id").isEqualTo(5);
    }

    @Test
    @DisplayName("新增回 201、更新回 200、刪除回 204")
    void write_returnsStatus() {
        when(stockQuoteService.createQuote(any())).thenReturn(Mono.just(quote));
        when(stockQuoteService.updateQuote(eq(5L), any())).thenReturn(Mono.just(quote));
        when(stockQuoteService.deleteQuote(5L)).thenReturn(Mono.empty());

        client.post().uri("/quotes").bodyValue(quote).exchange().expectStatus().isCreated();
        client.put().uri("/quotes/5").bodyValue(quote).exchange().expectStatus().isOk();
        client.delete().uri("/quotes/5").exchange().expectStatus().isNoContent();
        verify(stockQuoteService).deleteQuote(5L);
    }
}
