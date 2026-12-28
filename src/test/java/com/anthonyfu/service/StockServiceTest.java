package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anthonyfu.model.entity.Stock;
import com.anthonyfu.model.entity.StockPrice;
import com.anthonyfu.model.entity.StockQuote;
import com.anthonyfu.repository.StockPriceRepository;
import com.anthonyfu.repository.StockQuoteRepository;
import com.anthonyfu.repository.StockRepository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@DisplayName("StockService：股票基本資料")
class StockServiceTest {

    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 1, 31);

    private final Stock tsmc = Stock.builder().id(1L).symbol("2330").name("台積電").build();

    @Mock
    private StockRepository stockRepository;
    @Mock
    private StockPriceRepository stockPriceRepository;
    @Mock
    private StockQuoteRepository stockQuoteRepository;

    @InjectMocks
    private StockService stockService;

    @Test
    @DisplayName("清單、單一股票、報價與漲跌排行")
    void queries_returnRepositoryData() {
        StockQuote quote = StockQuote.builder().id(5L).build();
        when(stockRepository.findAll()).thenReturn(Flux.just(tsmc));
        when(stockRepository.findBySymbol("2330")).thenReturn(Mono.just(tsmc));
        when(stockRepository.findTopGainers(3)).thenReturn(Flux.just(tsmc));
        when(stockRepository.findTopLosers(3)).thenReturn(Flux.empty());
        when(stockQuoteRepository.findByStockSymbol("2330")).thenReturn(Mono.just(quote));

        StepVerifier.create(stockService.getAllStocks()).expectNext(tsmc).verifyComplete();
        StepVerifier.create(stockService.getStockBySymbol("2330")).expectNext(tsmc).verifyComplete();
        StepVerifier.create(stockService.getTopGainers(3)).expectNext(tsmc).verifyComplete();
        StepVerifier.create(stockService.getTopLosers(3)).verifyComplete();
        StepVerifier.create(stockService.getCurrentQuote("2330")).expectNext(quote).verifyComplete();
    }

    @Test
    @DisplayName("歷史股價以代號找到股票後，用股票 ID 查詢")
    void getHistoricalPrices_usesStockId() {
        StockPrice price = StockPrice.builder().id(9L).stockId(1L).build();
        when(stockRepository.findBySymbol("2330")).thenReturn(Mono.just(tsmc));
        when(stockPriceRepository.findByStockIdAndTradeDateBetweenOrderByTradeDate(1L, FROM, TO)).thenReturn(Flux.just(price));

        StepVerifier.create(stockService.getHistoricalPrices("2330", FROM, TO)).expectNext(price).verifyComplete();
    }

    @Test
    @DisplayName("查不到股票時歷史股價為空")
    void getHistoricalPrices_unknownSymbol_isEmpty() {
        when(stockRepository.findBySymbol("0000")).thenReturn(Mono.empty());

        StepVerifier.create(stockService.getHistoricalPrices("0000", FROM, TO)).verifyComplete();
    }

    @Test
    @DisplayName("新增股票與更新報價會儲存")
    void create_saves() {
        StockQuote quote = StockQuote.builder().id(5L).build();
        when(stockRepository.save(tsmc)).thenReturn(Mono.just(tsmc));
        when(stockQuoteRepository.save(quote)).thenReturn(Mono.just(quote));

        StepVerifier.create(stockService.createStock(tsmc)).expectNext(tsmc).verifyComplete();
        StepVerifier.create(stockService.updateQuote(quote)).expectNext(quote).verifyComplete();
    }

    @Test
    @DisplayName("更新時以資料庫的主鍵為準，不採用傳入的 ID")
    void updateStock_keepsExistingId() {
        Stock changed = Stock.builder().id(999L).symbol("2330").name("新名稱").build();
        when(stockRepository.findBySymbol("2330")).thenReturn(Mono.just(tsmc));
        when(stockRepository.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));

        StepVerifier.create(stockService.updateStock("2330", changed)).assertNext(saved -> {
            assertThat(saved.getId()).isEqualTo(1L);
            assertThat(saved.getName()).isEqualTo("新名稱");
        }).verifyComplete();
    }

    @Test
    @DisplayName("更新不存在的股票時不會新增")
    void updateStock_unknownSymbol_savesNothing() {
        when(stockRepository.findBySymbol("0000")).thenReturn(Mono.empty());

        StepVerifier.create(stockService.updateStock("0000", tsmc)).verifyComplete();
        verify(stockRepository, never()).save(any());
    }

    @Test
    @DisplayName("刪除找到的股票")
    void deleteStock_deletesExisting() {
        when(stockRepository.findBySymbol("2330")).thenReturn(Mono.just(tsmc));
        when(stockRepository.delete(tsmc)).thenReturn(Mono.empty());

        StepVerifier.create(stockService.deleteStock("2330")).verifyComplete();
        verify(stockRepository).delete(tsmc);
    }
}
